package com.medirdv.scheduling.grpc;

import io.grpc.*;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import java.io.FileInputStream;
import java.security.KeyStore;
import javax.net.ssl.KeyManagerFactory;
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
    private final String keyStorePath, keyStorePassword;
    private Server server;
    GrpcServer(SchedulingGrpcService service, @Value("${scheduling.grpc.enabled:false}") boolean enabled,
               @Value("${scheduling.grpc.secret:}") String secret, @Value("${scheduling.grpc.port:9093}") int port,
               @Value("${scheduling.grpc.tls-keystore:}") String keyStorePath, @Value("${scheduling.grpc.tls-password:}") String keyStorePassword) {
        this.service = service; this.enabled = enabled; this.secret = secret; this.port = port;
        this.keyStorePath = keyStorePath; this.keyStorePassword = keyStorePassword;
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
        try {
            if (keyStorePath.isBlank() != keyStorePassword.isBlank()) throw new IllegalStateException("Both Scheduling TLS keystore and password are required");
            boolean tls = !keyStorePath.isBlank();
            var builder = NettyServerBuilder.forAddress(new InetSocketAddress(tls || Boolean.parseBoolean(System.getenv("MEDIRDV_LOCAL_PLAINTEXT")) ? "0.0.0.0" : "127.0.0.1", port));
            if (tls) {
                var store = KeyStore.getInstance("PKCS12");
                try (var input = new FileInputStream(keyStorePath)) { store.load(input, keyStorePassword.toCharArray()); }
                var keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
                keys.init(store, keyStorePassword.toCharArray());
                builder.sslContext(GrpcSslContexts.configure(io.grpc.netty.shaded.io.netty.handler.ssl.SslContextBuilder.forServer(keys)).build());
            }
            server = builder.addService(ServerInterceptors.intercept(service, authentication)).build().start();
        } catch (Exception ex) { throw new IllegalStateException("Cannot start Scheduling gRPC server", ex); }
    }
    @Override public void stop() { if (server != null) { server.shutdownNow(); server = null; } }
    @Override public boolean isRunning() { return server != null && !server.isShutdown(); }
    int boundPort() { return server == null ? -1 : server.getPort(); }
}
