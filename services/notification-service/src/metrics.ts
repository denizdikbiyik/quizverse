import client from 'prom-client';

client.collectDefaultMetrics({ labels: { application: 'notification-service' } });

export const metrics = {
  registry: client.register,
  activeUsers: new client.Gauge({ name: 'quizverse_active_users', help: 'Users seen in the presence window' }),
  connections: new client.Gauge({ name: 'quizverse_socket_connections', help: 'Open Socket.IO connections' }),
  eventsConsumed: new client.Counter({
    name: 'quizverse_notification_events_total', help: 'Kafka events consumed', labelNames: ['type'],
  }),
};
