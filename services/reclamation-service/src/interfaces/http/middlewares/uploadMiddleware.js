import multer from 'multer';
import { ValidationDomainError } from '../../../domain/errors/DomainErrors.js';

export function createUploadMiddleware(uploadConfig) {
  const upload = multer({
    storage: multer.memoryStorage(),
    limits: {
      fileSize: uploadConfig.maxFileSizeBytes,
      files: 1,
    },
    fileFilter: (_req, file, cb) => {
      if (!uploadConfig.allowedMimeTypes.includes(file.mimetype)) {
        return cb(
          new ValidationDomainError(
            `Type MIME non autorisé : ${file.mimetype}`,
            [{ field: 'file', allowedMimeTypes: uploadConfig.allowedMimeTypes }]
          )
        );
      }
      return cb(null, true);
    },
  });

  const singleFile = upload.single('file');

  return function uploadMiddleware(req, res, next) {
    singleFile(req, res, (err) => {
      if (!err) {
        if (!req.file) {
          return next(
            new ValidationDomainError('Aucun fichier fourni dans le champ multipart "file"')
          );
        }
        return next();
      }
      return next(err);
    });
  };
}
