/** Externalized configuration (12-factor): everything comes from environment variables. */
export const config = {
  port: Number(process.env.PORT ?? 3000),
  serviceName: 'notification-service',
  kafkaBrokers: (process.env.KAFKA_BOOTSTRAP ?? 'kafka:9092').split(','),
  mongoUrl: process.env.MONGO_URL ?? 'mongodb://root:mongo_pw@mongodb:27017/?authSource=admin',
  mongoDb: 'notification',
  redisUrl: process.env.REDIS_URL ?? 'redis://:redis_pw@redis:6379',
  rabbitUrl: process.env.RABBIT_URL ?? 'amqp://quizverse:rabbit_pw@rabbitmq:5672',
  smtpHost: process.env.SMTP_HOST ?? 'mailpit',
  smtpPort: Number(process.env.SMTP_PORT ?? 1025),
  mailFrom: process.env.MAIL_FROM ?? 'QuizVerse <no-reply@quizverse.local>',
  jwksUrl: process.env.JWK_SET_URI ?? 'http://keycloak:8080/realms/quizverse/protocol/openid-connect/certs',
  issuer: process.env.JWT_ISSUER ?? 'http://localhost:8180/realms/quizverse',
  audience: 'quizverse-api',
  presenceWindowSec: 45,
};
