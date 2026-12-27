package link.e4all.translate;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.xhyrom.e4mc.shadow.io.netty.bootstrap.Bootstrap;
import dev.xhyrom.e4mc.shadow.io.netty.buffer.ByteBuf;
import dev.xhyrom.e4mc.shadow.io.netty.channel.ChannelFuture;
import dev.xhyrom.e4mc.shadow.io.netty.channel.ChannelHandler;
import dev.xhyrom.e4mc.shadow.io.netty.channel.ChannelHandlerContext;
import dev.xhyrom.e4mc.shadow.io.netty.channel.ChannelInboundHandlerAdapter;
import dev.xhyrom.e4mc.shadow.io.netty.channel.ChannelInitializer;
import dev.xhyrom.e4mc.shadow.io.netty.channel.EventLoopGroup;
import dev.xhyrom.e4mc.shadow.io.netty.channel.nio.NioEventLoopGroup;
import dev.xhyrom.e4mc.shadow.io.netty.channel.socket.DatagramChannel;
import dev.xhyrom.e4mc.shadow.io.netty.channel.socket.nio.NioDatagramChannel;
import dev.xhyrom.e4mc.shadow.io.netty.handler.codec.ByteToMessageCodec;
import dev.xhyrom.e4mc.shadow.io.netty.handler.ssl.util.InsecureTrustManagerFactory;
import dev.xhyrom.e4mc.shadow.io.netty.incubator.codec.quic.QuicChannel;
import dev.xhyrom.e4mc.shadow.io.netty.incubator.codec.quic.QuicClientCodecBuilder;
import dev.xhyrom.e4mc.shadow.io.netty.incubator.codec.quic.QuicSslContext;
import dev.xhyrom.e4mc.shadow.io.netty.incubator.codec.quic.QuicSslContextBuilder;
import dev.xhyrom.e4mc.shadow.io.netty.incubator.codec.quic.QuicStreamChannel;
import dev.xhyrom.e4mc.shadow.io.netty.incubator.codec.quic.QuicStreamType;
import dev.xhyrom.e4mc.shadow.io.netty.util.concurrent.Future;
import dev.xhyrom.e4mc.shadow.io.netty.util.concurrent.GenericFutureListener;
import org.tinylog.Logger;
import org.tinylog.TaggedLogger;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Host side of the public e4mc TCP relay for the legacy (Java 8) builds. A
 * vanilla Minecraft client connects to the assigned domain, so only the host
 * needs e4all installed. Each relay stream is handed to
 * {@link LegacyTunnelBridgeHandler}, which routes it through ViaProxy when
 * cross-version translation is on.
 */
public final class LegacyRelayHostTunnel {
    private static final TaggedLogger LOGGER = Logger.tag("e4all_legacy");
    private static final Gson GSON = new Gson();
    private static final int MAX_IDLE_TIMEOUT_SECONDS = 60;

    private final int localPort;
    private volatile boolean stopped;
    private volatile String assignedDomain;
    private volatile EventLoopGroup group;
    private volatile DatagramChannel datagramChannel;
    private volatile QuicChannel quicChannel;

    public LegacyRelayHostTunnel(final int localPort) {
        this.localPort = localPort;
    }

    public String assignedDomain() {
        return assignedDomain;
    }

    public void startAsync() {
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                LegacyRelayHostTunnel.this.start();
            }
        }, "e4all-public-relay");
        thread.setDaemon(true);
        thread.start();
    }

    private static final class RelayInfo {
        String id;
        String host;
        int port;
    }

    private static RelayInfo getRelay() throws Exception {
        LegacyTranslate.Options options = LegacyTranslate.options();
        if (options.publicRelayUseBroker) {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(options.publicRelayBrokerUrl);
                connection = (HttpURLConnection) url.openConnection();
                connection.setInstanceFollowRedirects(true);
                connection.setConnectTimeout(10_000);
                connection.setReadTimeout(10_000);
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("User-Agent", "e4all");
                int code = connection.getResponseCode();
                if (code != 200) {
                    throw new IllegalStateException("Relay broker returned HTTP " + code);
                }
                StringBuilder body = new StringBuilder();
                BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
                try {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        body.append(line);
                    }
                } finally {
                    reader.close();
                }
                RelayInfo info = GSON.fromJson(body.toString(), RelayInfo.class);
                if (info == null || info.host == null || info.host.trim().isEmpty() || info.port <= 0) {
                    throw new IllegalStateException("Relay broker returned an invalid relay");
                }
                if (info.id == null) {
                    info.id = "broker";
                }
                return info;
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
        RelayInfo info = new RelayInfo();
        info.id = "custom";
        info.host = options.publicRelayHost;
        info.port = options.publicRelayPort;
        return info;
    }

    private void start() {
        try {
            final RelayInfo relay = getRelay();
            LOGGER.info("e4all: public relay selected {} ({}:{})", relay.id, relay.host, relay.port);
            final NioEventLoopGroup loopGroup = new NioEventLoopGroup(2);
            this.group = loopGroup;
            QuicSslContext context = QuicSslContextBuilder.forClient()
                    .trustManager(InsecureTrustManagerFactory.INSTANCE)
                    .applicationProtocols("quiclime")
                    .build();
            final QuicSslContext sslContext = context;
            ChannelHandler codec = new QuicClientCodecBuilder()
                    .sslContext(context)
                    .sslEngineProvider(it -> sslContext.newEngine(it.alloc(), relay.host, relay.port))
                    .initialMaxStreamsBidirectional(512)
                    .maxIdleTimeout(MAX_IDLE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .initialMaxData(4611686018427387903L)
                    .initialMaxStreamDataBidirectionalRemote(1250000)
                    .initialMaxStreamDataBidirectionalLocal(1250000)
                    .initialMaxStreamDataUnidirectional(1250000)
                    .build();
            new Bootstrap()
                    .group(loopGroup)
                    .channel(NioDatagramChannel.class)
                    .handler(codec)
                    .bind(0)
                    .addListener(new GenericFutureListener<ChannelFuture>() {
                        @Override
                        public void operationComplete(ChannelFuture bindFuture) {
                            if (!bindFuture.isSuccess()) {
                                fail(bindFuture.cause());
                                return;
                            }
                            if (stopped) {
                                bindFuture.channel().close();
                                return;
                            }
                            final DatagramChannel datagram = (DatagramChannel) bindFuture.channel();
                            datagramChannel = datagram;
                            final InetSocketAddress remoteAddress;
                            try {
                                remoteAddress = new InetSocketAddress(resolvePreferIpv4(relay.host), relay.port);
                            } catch (Throwable t) {
                                fail(t);
                                return;
                            }
                            QuicChannel.newBootstrap(datagram)
                                    .streamHandler(new ChannelInitializer<QuicStreamChannel>() {
                                        @Override
                                        protected void initChannel(QuicStreamChannel ch) {
                                            ch.pipeline().addLast(new LegacyTunnelBridgeHandler(LegacyRelayHostTunnel.this.localPort));
                                        }
                                    })
                                    .handler(new ChannelInboundHandlerAdapter() {
                                        @Override
                                        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
                                            LOGGER.warn("e4all: public relay channel error", cause);
                                            fail(cause);
                                        }

                                        @Override
                                        public void channelInactive(ChannelHandlerContext ctx) {
                                            if (!stopped) {
                                                LOGGER.warn("e4all: public relay connection ended; direct P2P hosting is still active.");
                                            }
                                        }
                                    })
                                    .remoteAddress(remoteAddress)
                                    .connect()
                                    .addListener(new GenericFutureListener<Future<QuicChannel>>() {
                                        @Override
                                        public void operationComplete(Future<QuicChannel> connectFuture) {
                                            if (!connectFuture.isSuccess()) {
                                                fail(connectFuture.cause());
                                                return;
                                            }
                                            if (stopped) {
                                                return;
                                            }
                                            final QuicChannel channel = connectFuture.getNow();
                                            quicChannel = channel;
                                            channel.createStream(QuicStreamType.BIDIRECTIONAL,
                                                    new ChannelInitializer<QuicStreamChannel>() {
                                                        @Override
                                                        protected void initChannel(QuicStreamChannel ch) {
                                                            ch.pipeline().addLast(new ControlCodec(),
                                                                    new dev.xhyrom.e4mc.shadow.io.netty.channel.SimpleChannelInboundHandler<ControlCodec.ControlMessage>() {
                                                                        @Override
                                                                        protected void channelRead0(ChannelHandlerContext ctx, ControlCodec.ControlMessage msg) {
                                                                            if (msg instanceof ControlCodec.DomainAssigned) {
                                                                                ControlCodec.DomainAssigned assigned = (ControlCodec.DomainAssigned) msg;
                                                                                assignedDomain = assigned.domain;
                                                                                LOGGER.info("e4all: public relay domain assigned: {}", assigned.domain);
                                                                                LegacyTranslate.notifyDomain(assigned.domain);
                                                                            }
                                                                        }
                                                                    });
                                                        }
                                                    }).addListener(new GenericFutureListener<Future<QuicStreamChannel>>() {
                                                @Override
                                                public void operationComplete(Future<QuicStreamChannel> streamFuture) {
                                                    if (!streamFuture.isSuccess()) {
                                                        fail(streamFuture.cause());
                                                        return;
                                                    }
                                                    QuicStreamChannel stream = streamFuture.getNow();
                                                    stream.writeAndFlush(new ControlCodec.ProbeCapabilities());
                                                    stream.writeAndFlush(new ControlCodec.RequestDomainAssignment());
                                                    channel.closeFuture().addListener(new GenericFutureListener<Future<? super Void>>() {
                                                        @Override
                                                        public void operationComplete(Future<? super Void> ignored) {
                                                            DatagramChannel dc = datagramChannel;
                                                            if (dc != null) {
                                                                dc.close();
                                                            }
                                                        }
                                                    });
                                                }
                                            });
                                        }
                                    });
                        }
                    });
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static InetAddress resolvePreferIpv4(String host) throws java.net.UnknownHostException {
        InetAddress[] all = InetAddress.getAllByName(host);
        for (InetAddress address : all) {
            if (address instanceof java.net.Inet4Address) {
                return address;
            }
        }
        return all[0];
    }

    private void fail(Throwable t) {
        if (stopped) {
            return;
        }
        String detail = t == null ? "unknown error" : (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
        LOGGER.warn("e4all: public relay unavailable ({}); direct P2P hosting is still active.", detail);
    }

    public void stop() {
        stopped = true;
        try {
            if (quicChannel != null) {
                quicChannel.close();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (datagramChannel != null) {
                datagramChannel.close();
            }
        } catch (Throwable ignored) {
        }
        quicChannel = null;
        datagramChannel = null;
        EventLoopGroup loopGroup = this.group;
        this.group = null;
        if (loopGroup != null) {
            try {
                loopGroup.shutdownGracefully();
            } catch (Throwable ignored) {
            }
        }
    }

    private static final class ControlCodec extends ByteToMessageCodec<ControlCodec.ControlMessage> {
        interface ControlMessage {
        }

        static final class ProbeCapabilities implements ControlMessage {
            String kind = "probe_capabilities";
        }

        static final class RequestDomainAssignment implements ControlMessage {
            String kind = "request_domain_assignment";
        }

        static final class DomainAssigned implements ControlMessage {
            String kind = "domain_assignment_complete";
            String domain;
        }

        @Override
        protected void encode(ChannelHandlerContext ctx, ControlMessage msg, ByteBuf out) {
            byte[] json = GSON.toJson(msg).getBytes(StandardCharsets.UTF_8);
            int value = json.length;
            while ((value & 0xffffff80) != 0) {
                out.writeByte((value & 0x7f) | 0x80);
                value >>>= 7;
            }
            out.writeByte(value);
            out.writeBytes(json);
        }

        @Override
        protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
            in.markReaderIndex();
            int size = 0;
            int shift = 0;
            byte b;
            do {
                if (!in.isReadable()) {
                    in.resetReaderIndex();
                    return;
                }
                b = in.readByte();
                size |= (b & 0x7f) << shift;
                shift += 7;
                if (shift > 35) {
                    throw new IllegalArgumentException("Control message length is too large");
                }
            } while ((b & 0x80) != 0);
            if (in.readableBytes() < size) {
                in.resetReaderIndex();
                return;
            }
            byte[] bytes = new byte[size];
            in.readBytes(bytes);
            JsonObject json = GSON.fromJson(new String(bytes, StandardCharsets.UTF_8), JsonObject.class);
            if (json == null || !json.has("kind")) {
                return;
            }
            String kind = json.get("kind").getAsString();
            if ("domain_assignment_complete".equals(kind)) {
                DomainAssigned assigned = GSON.fromJson(json, DomainAssigned.class);
                if (assigned != null && assigned.domain != null) {
                    out.add(assigned);
                }
            }
        }
    }
}
