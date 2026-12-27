package link.e4all.translate;

import dev.xhyrom.e4mc.shadow.io.netty.buffer.ByteBuf;
import dev.xhyrom.e4mc.shadow.io.netty.buffer.Unpooled;
import dev.xhyrom.e4mc.shadow.io.netty.channel.Channel;
import dev.xhyrom.e4mc.shadow.io.netty.channel.ChannelHandlerContext;
import dev.xhyrom.e4mc.shadow.io.netty.channel.ChannelInboundHandlerAdapter;
import dev.xhyrom.e4mc.shadow.io.netty.util.ReferenceCountUtil;
import org.tinylog.Logger;
import org.tinylog.TaggedLogger;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Pipes one public relay QUIC stream (raw Minecraft bytes) to the local
 * ViaProxy frontend. When cross-version translation is off or unavailable, it
 * connects to the host's local LAN relay port so same-version vanilla guests
 * still join without the mod.
 */
public final class LegacyTunnelBridgeHandler extends ChannelInboundHandlerAdapter {
    private static final TaggedLogger LOGGER = Logger.tag("e4all_legacy");
    private static final long PROXY_WAIT_MS = 90_000L;

    private final BlockingQueue<byte[]> inbound = new LinkedBlockingQueue<byte[]>();
    private final int fallbackPort;
    private volatile Socket socket;
    private volatile boolean closed;

    public LegacyTunnelBridgeHandler(final int fallbackPort) {
        this.fallbackPort = fallbackPort;
    }

    @Override
    public void channelActive(final ChannelHandlerContext ctx) {
        final Channel channel = ctx.channel();
        final Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                LegacyTunnelBridgeHandler.this.pump(channel);
            }
        }, "e4all-relay-tunnel-" + Integer.toHexString(System.identityHashCode(channel)));
        thread.setDaemon(true);
        thread.start();
        ctx.fireChannelActive();
    }

    private void pump(final Channel channel) {
        try {
            int port = this.fallbackPort;
            if (ViaProxyServer.isEnabled()) {
                try {
                    port = ViaProxyServer.get().awaitProxyPort(PROXY_WAIT_MS);
                } catch (Throwable t) {
                    LOGGER.warn("e4all cross-version: ViaProxy is unavailable ({}), using the direct LAN port for same-version guests",
                            ViaProxyServer.get().lastError());
                    port = this.fallbackPort;
                }
            }
            if (port <= 0) {
                throw new IOException("No local LAN port is available.");
            }
            final Socket connection = new Socket();
            connection.setTcpNoDelay(true);
            connection.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 5000);
            if (this.closed) {
                connection.close();
                return;
            }
            this.socket = connection;

            final Thread reader = new Thread(new Runnable() {
                @Override
                public void run() {
                    LegacyTunnelBridgeHandler.this.readFromLocal(channel, connection);
                }
            }, "e4all-relay-tunnel-up-" + Integer.toHexString(System.identityHashCode(channel)));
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
            if (!this.closed) {
                String message = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
                LOGGER.warn("e4all: relay tunnel bridge stopped: {}", message);
            }
            this.closeSocket();
            channel.close();
        }
    }

    private void readFromLocal(final Channel channel, final Socket connection) {
        try (InputStream in = connection.getInputStream()) {
            final byte[] buffer = new byte[16 * 1024];
            int read;
            while (!this.closed && (read = in.read(buffer)) != -1) {
                if (read > 0) {
                    channel.writeAndFlush(Unpooled.copiedBuffer(buffer, 0, read));
                }
            }
        } catch (IOException ignored) {
        } finally {
            this.closeSocket();
            channel.close();
        }
    }

    @Override
    public void channelRead(final ChannelHandlerContext ctx, final Object msg) {
        try {
            if (msg instanceof ByteBuf) {
                final ByteBuf buf = (ByteBuf) msg;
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
            LOGGER.debug("e4all: relay tunnel channel error: {}", cause.getMessage());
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
