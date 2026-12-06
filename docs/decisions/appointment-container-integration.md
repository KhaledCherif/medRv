# Local container integration

The local university demo uses HTTP between containers, authenticated plaintext gRPC for Scheduling and authenticated AMQP for RabbitMQ. Private service endpoints continue to require their dedicated service secrets. Gmail SMTP uses STARTTLS. Scheduling binds its gRPC listener to the Docker network through SCHEDULING_GRPC_BIND_ADDRESS. Existing database and RabbitMQ volumes are preserved. Keep database passwords and encryption keys stable when retaining data.
