package link.e4all.translate;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelInitializer;

/**
 * Creates a raw TCP bridge from every accepted e4all tunnel connection to the
 * local ViaProxy listener. One initializer is safe to share; each channel gets
 * its own handler instance.
 *
 * <p>If the ViaProxy process cannot be started, the handler falls back to the
 * original integrated-server child handler so normal same-version joins keep
 * working.</p>
 */
public final class TunnelBridgeInitializer extends ChannelInitializer<Channel> {

    private final ChannelHandler fallbackHandler;

    public TunnelBridgeInitializer(final ChannelHandler fallbackHandler) {
        this.fallbackHandler = fallbackHandler;
    }

    public ChannelHandler fallbackHandler() {
        return this.fallbackHandler;
    }

    public static ChannelHandler unwrap(ChannelHandler handler) {
        return handler instanceof TunnelBridgeInitializer initializer ? initializer.fallbackHandler() : handler;
    }

    @Override
    protected void initChannel(final Channel channel) {
        channel.pipeline().addLast(new TunnelBridgeHandler(this.fallbackHandler));
    }
}
