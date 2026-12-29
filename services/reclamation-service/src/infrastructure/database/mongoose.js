import mongoose from 'mongoose';

export async function connectDatabase(uri, logger) {
  mongoose.set('strictQuery', true);
  await mongoose.connect(uri);
  if (logger) {
    logger.info({ db: mongoose.connection.name }, 'Connexion MongoDB établie');
  }
}

export async function disconnectDatabase(logger) {
  if (mongoose.connection.readyState !== 0) {
    await mongoose.disconnect();
    if (logger) {
      logger.info('Connexion MongoDB fermée');
    }
  }
}

export function isDatabaseConnected() {
  return mongoose.connection.readyState === 1;
}
