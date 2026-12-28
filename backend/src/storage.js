import { createReadStream } from 'node:fs';
import { copyFile, mkdir, rm } from 'node:fs/promises';
import path from 'node:path';
import { DeleteObjectCommand, GetObjectCommand, PutObjectCommand, S3Client } from '@aws-sdk/client-s3';
import { getSignedUrl } from '@aws-sdk/s3-request-presigner';
import { sign } from './signing.js';

const TTL_SECONDS = 15 * 60;

/** Disco local, para desarrollo o un servidor pequeño. */
function localStorage({ dataDir, signingSecret }) {
  const root = path.join(dataDir, 'media');
  const resolve = (key) => path.join(root, path.basename(key));
  return {
    localRoot: root,
    async put(key, file) { await mkdir(root, { recursive: true }); await copyFile(file, resolve(key)); },
    remove: (key) => rm(resolve(key), { force: true }),
    async temporaryUrl(key) {
      const expires = Date.now() + TTL_SECONDS * 1000;
      return `/media/${key}?expires=${expires}&signature=${sign(signingSecret, `media:${key}`, expires)}`;
    },
  };
}

/** Cualquier servicio compatible con S3 (AWS, Cloudflare R2, MinIO…). El bucket puede ser privado. */
function s3Storage({ s3 }) {
  const client = new S3Client({
    region: s3.region, endpoint: s3.endpoint, forcePathStyle: Boolean(s3.endpoint),
    credentials: { accessKeyId: s3.accessKeyId, secretAccessKey: s3.secretAccessKey },
  });
  const Bucket = s3.bucket;
  return {
    put: (Key, file, ContentType, ContentLength) =>
      client.send(new PutObjectCommand({ Bucket, Key, Body: createReadStream(file), ContentType, ContentLength })),
    remove: (Key) => client.send(new DeleteObjectCommand({ Bucket, Key })),
    temporaryUrl: (Key) => getSignedUrl(client, new GetObjectCommand({ Bucket, Key }), { expiresIn: TTL_SECONDS }),
  };
}

export const openStorage = (config) => (config.s3 ? s3Storage(config) : localStorage(config));
