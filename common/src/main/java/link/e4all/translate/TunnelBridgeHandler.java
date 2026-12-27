package link.e4all.translate;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.util.ReferenceCountUtil;
import link.e4all.E4allClient;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Pipes one accepted Dialtone tunnel connection (raw Minecraft bytes) to the
 * local ViaProxy frontend and back. ViaProxy translates the guest's client
 * version to the host's integrated server version.
 */
public final class TunnelBridgeHandler extends ChannelInboundHandlerAdapter {

    private static final long PROXY_WAIT_MS = 90_000L;

    private final BlockingQueue<byte[]> inbound = new LinkedBlockingQueue<>();
    private final ChannelHandler fallbackHandler;
    private volatile Socket socket;
    private volatile boolean closed;
    private volatile boolean fallbackUsed;

    public TunnelBridgeHandler(final ChannelHandler fallbackHandler) {
        this.fallbackHandler = fallbackHandler;
    }

    @Override
    public void channelActive(final ChannelHandlerContext ctx) {
        final Thread thread = new Thread(
                () -> this.pump(ctx.channel()),
                "e4all-via-tunnel-" + Integer.toHexString(System.identityHashCode(ctx.channel()))
        );
        thread.setDaemon(true);
        thread.start();
        ctx.fireChannelActive();
    }

    private void pump(final Channel channel) {
        try {
            final int port = ViaTranslationServer.get().awaitProxyPort(PROXY_WAIT_MS);
            final Socket connection = new Socket();
            connection.setTcpNoDelay(true);
            connection.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 5000);
            if (this.closed) {
                connection.close();
                return;
            }
            this.socket = connection;

            final Thread reader = new Thread(
                    () -> this.readFromProxy(channel, connection),
                    "e4all-via-tunnel-up-" + Integer.toHexString(System.identityHashCode(channel))
            );
            reader.setDaemon(true);
            reader.start();

            final OutputStream out = connection.getOutputStream();
            while (!this.closed) {
                final byte[] data = this.inbound.poll(100L, TimeUnit.MILLISECONDS);
                if (data != null) {
                    out.write(data);
                    out.flush();
                }
            }
        } catch (Throwable t) {
            if (!this.closed && this.socket == null && this.fallbackHandler != null && !this.fallbackUsed) {
                this.fallbackUsed = true;
                if (this.fallbackToServer(channel)) {
                    return;
                }
            }
            if (!this.closed) {
                final String message = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
                E4allClient.LOGGER.warn("e4all cross-version: tunnel bridge stopped: {}", message);
            }
            this.closeSocket();
            channel.close();
        }
    }

    /**
     * Hands the channel to the integrated server's normal child handler when
     * ViaProxy is not available, preserving same-version e4all hosting.
     */
    private boolean fallbackToServer(final Channel channel) {
        try {
            E4allClient.LOGGER.warn(
                    "e4all cross-version: ViaProxy is unavailable ({}), using the direct tunnel for same-version guests",
                    ViaTranslationServer.get().lastError()
            );
            channel.eventLoop().execute(() -> {
                try {
                    if (!channel.isActive()) {
                        return;
                    }
                    channel.pipeline().remove(this);
                    channel.pipeline().addLast(this.fallbackHandler);
                    channel.pipeline().fireChannelActive();
                    final List<byte[]> queued = new ArrayList<>();
                    this.inbound.drainTo(queued);
                    for (final byte[] data : queued) {
                        channel.pipeline().fireChannelRead(Unpooled.wrappedBuffer(data));
                    }
                    if (!queued.isEmpty()) {
                        channel.pipeline().fireChannelReadComplete();
                    }
                } catch (Throwable t) {
                    E4allClient.LOGGER.warn("e4all cross-version: direct tunnel fallback failed: {}", t.getMessage());
                    channel.close();
                }
            });
            return true;
        } catch (Throwable t) {
            E4allClient.LOGGER.warn("e4all cross-version: direct tunnel fallback failed: {}", t.getMessage());
            return false;
        }
    }

    private void readFromProxy(final Channel channel, final Socket connection) {
        try (InputStream in = connection.getInputStream()) {
            final byte[] buffer = new byte[16 * 1024];
            int read;
            while (!this.closed && (read = in.read(buffer)) != -1) {
                if (read > 0) {
                    channel.writeAndFlush(Unpooled.copiedBuffer(buffer, 0, read));
                }
            }
        } catch (IOException ignored) {
            // Normal when the guest or proxy closes the connection.
        } finally {
            this.closeSocket();
            channel.close();
        }
    }

    @Override
    public void channelRead(final ChannelHandlerContext ctx, final Object msg) {
        try {
            if (msg instanceof ByteBuf buf) {
                if (buf.isReadable()) {
                    final byte[] data = new byte[buf.readableBytes()];
                    buf.readBytes(data);
                    this.inbound.offer(data);
                }
            }
        } finally {
            ReferenceCountUtil.release(msg);
        }
    }

    @Override
    public void channelInactive(final ChannelHandlerContext ctx) {
        this.closed = true;
        this.closeSocket();
        ctx.fireChannelInactive();
    }

    @Override
    public void exceptionCaught(final ChannelHandlerContext ctx, final Throwable cause) {
        if (!this.closed) {
            E4allClient.LOGGER.debug("e4all cross-version: tunnel channel error: {}", cause.getMessage());
        }
        this.closed = true;
        this.closeSocket();
        ctx.close();
    }

    private void closeSocket() {
        final Socket current = this.socket;
        this.socket = null;
        if (current != null) {
            try {
                current.close();
            } catch (IOException ignored) {
            }
        }
    }
}
