import multer from 'multer';
import mongoose from 'mongoose';
import { DomainError } from '../../../domain/errors/DomainErrors.js';

export function createErrorHandler(logger) {
  return function errorHandler(err, req, res, _next) {
    if (err instanceof DomainError) {
      return res.status(err.statusCode).json({
        code: err.code,
        message: err.message,
        ...(err.details ? { details: err.details } : {}),
        error: {
          code: err.code,
          message: err.message,
          ...(err.details ? { details: err.details } : {}),
        },
      });
    }

    if (err instanceof multer.MulterError) {
      const code = err.code === 'LIMIT_FILE_SIZE' ? 'FILE_TOO_LARGE' : 'UPLOAD_ERROR';
      const message =
        err.code === 'LIMIT_FILE_SIZE'
          ? 'La taille du fichier dépasse la limite autorisée'
          : `Erreur lors du téléversement du fichier : ${err.message}`;

      return res.status(400).json({
        code,
        message,
        error: {
          code,
          message,
        },
      });
    }

    if (err instanceof SyntaxError && err.status === 400 && 'body' in err) {
      const code = 'INVALID_JSON';
      const message = 'Corps JSON malformé';
      return res.status(400).json({
        code,
        message,
        error: {
          code,
          message,
        },
      });
    }

    if (err instanceof mongoose.Error.ValidationError) {
      const code = 'VALIDATION_ERROR';
      const message = 'Données invalides';
      const details = Object.values(err.errors).map((e) => ({
        field: e.path,
        message: e.message,
      }));
      return res.status(400).json({
        code,
        message,
        details,
        error: {
          code,
          message,
          details,
        },
      });
    }

    if (err?.name === 'VersionError') {
      const code = 'OPTIMISTIC_LOCK_CONFLICT';
      const message = 'La réclamation a été modifiée concurremment. Veuillez réessayer.';
      return res.status(409).json({
        code,
        message,
        error: {
          code,
          message,
        },
      });
    }

    if (logger) {
      logger.error(
        {
          err,
          method: req.method,
          url: req.originalUrl,
        },
        'Erreur serveur non gérée'
      );
    }

    const code = 'INTERNAL_SERVER_ERROR';
    const message = 'Une erreur interne est survenue';
    return res.status(500).json({
      code,
      message,
      error: {
        code,
        message,
      },
    });
  };
}
