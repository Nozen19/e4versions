package link.e4all.translate;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.epoll.EpollDatagramChannel;
import io.netty.channel.epoll.EpollEventLoopGroup;
import io.netty.channel.epoll.EpollIoHandler;
import io.netty.channel.kqueue.KQueueDatagramChannel;
import io.netty.channel.kqueue.KQueueEventLoopGroup;
import io.netty.channel.kqueue.KQueueIoHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.DatagramChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.handler.codec.ByteToMessageCodec;
import io.netty.incubator.codec.quic.QuicChannel;
import io.netty.incubator.codec.quic.QuicClientCodecBuilder;
import io.netty.incubator.codec.quic.QuicSslContext;
import io.netty.incubator.codec.quic.QuicSslContextBuilder;
import io.netty.incubator.codec.quic.QuicStreamChannel;
import io.netty.incubator.codec.quic.QuicStreamType;
import link.e4all.Config;
import link.e4all.E4allClient;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Host side of the public e4mc TCP relay. A vanilla Minecraft client can
 * connect to the assigned domain, so only the host needs e4all installed.
 * Every relay stream is handed to the local ViaProxy bridge, which lets the
 * vanilla guest use any Minecraft version.
 */
public final class RelayHostTunnel {
    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final int MAX_IDLE_TIMEOUT_SECONDS = 60;

    private final ChannelHandler fallbackHandler;
    private final EventLoopGroup group;
    private final Consumer<String> onDomain;
    private final Runnable onLost;

    private volatile boolean stopped;
    private volatile String assignedDomain;
    private volatile DatagramChannel datagramChannel;
    private volatile QuicChannel quicChannel;
    private volatile ScheduledFuture<?> keepalive;

    public RelayHostTunnel(ChannelHandler fallbackHandler, EventLoopGroup group,
                           Consumer<String> onDomain, Runnable onLost) {
        this.fallbackHandler = fallbackHandler;
        this.group = group;
        this.onDomain = onDomain;
        this.onLost = onLost;
    }

    public String assignedDomain() {
        return assignedDomain;
    }

    public void startAsync() {
        Thread thread = new Thread(this::start, "e4all-public-relay");
        thread.setDaemon(true);
        thread.start();
    }

    private static final class RelayInfo {
        String id;
        String host;
        int port;
    }

    private static RelayInfo getRelay() throws Exception {
        boolean useBroker = true;
        String brokerUrl = "https://broker.e4mc.link/getBestRelay";
        String relayHost = "test.e4mc.link";
        int relayPort = 25575;
        try {
            useBroker = Config.INSTANCE.publicRelayUseBroker.value();
            brokerUrl = Config.INSTANCE.publicRelayBrokerUrl.value();
            relayHost = Config.INSTANCE.publicRelayHost.value();
            relayPort = Config.INSTANCE.publicRelayPort.value();
        } catch (Throwable ignored) {}
        if (useBroker) {
            HttpRequest request = HttpRequest.newBuilder(new URI(brokerUrl))
                    .header("Accept", "application/json")
                    .header("User-Agent", "e4all")
                    .build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Relay broker returned HTTP " + response.statusCode());
            }
            RelayInfo info = GSON.fromJson(response.body(), RelayInfo.class);
            if (info == null || info.host == null || info.host.isBlank() || info.port <= 0) {
                throw new IllegalStateException("Relay broker returned an invalid relay");
            }
            return info;
        }
        RelayInfo info = new RelayInfo();
        info.id = "custom";
        info.host = relayHost;
        info.port = relayPort;
        return info;
    }

    private void start() {
        try {
            RelayInfo relay = getRelay();
            E4allClient.LOGGER.info("e4all: public relay selected {} ({}:{})", relay.id, relay.host, relay.port);
            QuicSslContext context = QuicSslContextBuilder.forClient()
                    .applicationProtocols("quiclime")
                    .build();
            var codec = new QuicClientCodecBuilder()
                    .sslContext(context)
                    .sslEngineProvider(it -> context.newEngine(it.alloc(), relay.host, relay.port))
                    .initialMaxStreamsBidirectional(512)
                    .maxIdleTimeout(MAX_IDLE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .initialMaxData(4611686018427387903L)
                    .initialMaxStreamDataBidirectionalRemote(1250000)
                    .initialMaxStreamDataBidirectionalLocal(1250000)
                    .initialMaxStreamDataUnidirectional(1250000)
                    .build();
            Class<? extends DatagramChannel> channelClass = datagramClass(this.group);
            new Bootstrap()
                    .group(this.group)
                    .channel(channelClass)
                    .handler(codec)
                    .bind(0)
                    .addListener(bindFuture -> {
                        if (!bindFuture.isSuccess()) {
                            fail(bindFuture.cause());
                            return;
                        }
                        if (this.stopped) {
                            ((ChannelFuture) bindFuture).channel().close();
                            return;
                        }
                        this.datagramChannel = (DatagramChannel) ((ChannelFuture) bindFuture).channel();
                        QuicChannel.newBootstrap(this.datagramChannel)
                                .streamHandler(new ChannelInitializer<QuicStreamChannel>() {
                                    @Override
                                    protected void initChannel(QuicStreamChannel ch) {
                                        if (ViaTranslationServer.isEnabled()) {
                                            ch.pipeline().addLast(new TunnelBridgeHandler(fallbackHandler));
                                        } else if (fallbackHandler != null) {
                                            ch.pipeline().addLast(fallbackHandler);
                                        }
                                    }
                                })
                                .handler(new ChannelInboundHandlerAdapter() {
                                    @Override
                                    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
                                        E4allClient.LOGGER.warn("e4all: public relay channel error", cause);
                                        fail(cause);
                                    }

                                    @Override
                                    public void channelInactive(ChannelHandlerContext ctx) {
                                        cancelKeepalive();
                                        if (!stopped && onLost != null) {
                                            onLost.run();
                                        }
                                    }
                                })
                                .remoteAddress(new InetSocketAddress(resolvePreferIpv4(relay.host), relay.port))
                                .connect()
                                .addListener(connectFuture -> {
                                    if (!connectFuture.isSuccess()) {
                                        fail(connectFuture.cause());
                                        return;
                                    }
                                    if (this.stopped) {
                                        return;
                                    }
                                    this.quicChannel = (QuicChannel) connectFuture.getNow();
                                    this.quicChannel.createStream(QuicStreamType.BIDIRECTIONAL,
                                            new ChannelInitializer<QuicStreamChannel>() {
                                                @Override
                                                protected void initChannel(QuicStreamChannel ch) {
                                                    ch.pipeline().addLast(new ControlCodec(),
                                                            new SimpleChannelInboundHandler<ControlCodec.ControlMessage>() {
                                                                @Override
                                                                protected void channelRead0(ChannelHandlerContext ctx, ControlCodec.ControlMessage msg) {
                                                                    if (msg instanceof ControlCodec.DomainAssigned domain) {
                                                                        assignedDomain = domain.domain;
                                                                        E4allClient.LOGGER.info("e4all: public relay domain assigned: {}", domain.domain);
                                                                        if (onDomain != null) {
                                                                            onDomain.accept(domain.domain);
                                                                        }
                                                                    }
                                                                }
                                                            });
                                                }
                                            }).addListener(streamFuture -> {
                                                if (!streamFuture.isSuccess()) {
                                                    fail(streamFuture.cause());
                                                    return;
                                                }
                                                QuicStreamChannel stream = (QuicStreamChannel) streamFuture.getNow();
                                                stream.writeAndFlush(new ControlCodec.ProbeCapabilities());
                                                stream.writeAndFlush(new ControlCodec.RequestDomainAssignment());
                                                this.quicChannel.closeFuture().addListener(ignored -> {
                                                    DatagramChannel dc = this.datagramChannel;
                                                    if (dc != null) dc.close();
                                                });
                                            });
                                });
                    });
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static Class<? extends DatagramChannel> datagramClass(EventLoopGroup group) {
        if (group instanceof EpollEventLoopGroup) return EpollDatagramChannel.class;
        if (group instanceof NioEventLoopGroup) return NioDatagramChannel.class;
        if (group instanceof KQueueEventLoopGroup) return KQueueDatagramChannel.class;
        if (group instanceof MultiThreadIoEventLoopGroup mig) {
            if (mig.isIoType(EpollIoHandler.class)) return EpollDatagramChannel.class;
            if (mig.isIoType(NioIoHandler.class)) return NioDatagramChannel.class;
            if (mig.isIoType(KQueueIoHandler.class)) return KQueueDatagramChannel.class;
        }
        return NioDatagramChannel.class;
    }

    private static InetAddress resolvePreferIpv4(String host) throws java.net.UnknownHostException {
        InetAddress[] all = InetAddress.getAllByName(host);
        for (InetAddress address : all) {
            if (address instanceof Inet4Address) return address;
        }
        return all[0];
    }

    private void startKeepalive(QuicChannel channel) {
        cancelKeepalive();
        keepalive = channel.eventLoop().scheduleAtFixedRate(() -> {
            if (!channel.isActive()) {
                cancelKeepalive();
                return;
            }
            channel.flush();
        }, 5, 5, TimeUnit.SECONDS);
    }

    private void cancelKeepalive() {
        ScheduledFuture<?> future = keepalive;
        if (future != null && !future.isCancelled()) future.cancel(false);
        keepalive = null;
    }

    private void fail(Throwable t) {
        if (stopped) return;
        String detail = t == null ? "unknown error" : (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
        E4allClient.LOGGER.warn("e4all: public relay unavailable ({}); direct P2P hosting is still active.", detail);
        if (onLost != null) onLost.run();
    }

    public void stop() {
        stopped = true;
        cancelKeepalive();
        try { if (quicChannel != null) quicChannel.close(); } catch (Throwable ignored) {}
        try { if (datagramChannel != null) datagramChannel.close(); } catch (Throwable ignored) {}
        quicChannel = null;
        datagramChannel = null;
    }

    private static final class ControlCodec extends ByteToMessageCodec<ControlCodec.ControlMessage> {
        interface ControlMessage {}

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
                if (shift > 35) throw new IllegalArgumentException("Control message length is too large");
            } while ((b & 0x80) != 0);
            if (in.readableBytes() < size) {
                in.resetReaderIndex();
                return;
            }
            byte[] bytes = new byte[size];
            in.readBytes(bytes);
            JsonObject json = GSON.fromJson(new String(bytes, StandardCharsets.UTF_8), JsonObject.class);
            if (json == null || !json.has("kind")) return;
            String kind = json.get("kind").getAsString();
            if ("domain_assignment_complete".equals(kind)) {
                DomainAssigned assigned = GSON.fromJson(json, DomainAssigned.class);
                if (assigned != null && assigned.domain != null) out.add(assigned);
            }
        }
    }
}
