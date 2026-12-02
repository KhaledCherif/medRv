package com.medirdv.scheduling;

import io.grpc.*;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

@Component
class GrpcServer implements SmartLifecycle {
    private static final Metadata.Key<String> AUTH = Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
    private final SchedulingGrpcService service;
    private final boolean enabled;
    private final String secret;
    private final int port;
    private Server server;
    GrpcServer(SchedulingGrpcService service, @Value("${scheduling.grpc.enabled:false}") boolean enabled,
               @Value("${scheduling.grpc.secret:}") String secret, @Value("${scheduling.grpc.port:9093}") int port) {
        this.service = service; this.enabled = enabled; this.secret = secret; this.port = port;
    }
    @Override public void start() {
        if (!enabled) return;
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) throw new IllegalStateException("Scheduling gRPC secret must contain at least 32 bytes");
        ServerInterceptor authentication = new ServerInterceptor() {
            @Override public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
                String provided = headers.get(AUTH);
                if (provided == null || !MessageDigest.isEqual(("Bearer " + secret).getBytes(StandardCharsets.UTF_8), provided.getBytes(StandardCharsets.UTF_8))) {
                    call.close(Status.UNAUTHENTICATED.withDescription("Service authentication required."), new Metadata());
                    return new ServerCall.Listener<>() {};
                }
                return next.startCall(call, headers);
            }
        };
        try { server = NettyServerBuilder.forAddress(new InetSocketAddress("127.0.0.1", port)).addService(ServerInterceptors.intercept(service, authentication)).build().start(); }
        catch (java.io.IOException ex) { throw new IllegalStateException("Cannot start Scheduling gRPC server", ex); }
    }
    @Override public void stop() { if (server != null) { server.shutdownNow(); server = null; } }
    @Override public boolean isRunning() { return server != null && !server.isShutdown(); }
    int boundPort() { return server == null ? -1 : server.getPort(); }
}
