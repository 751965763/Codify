export const SUPPORTED_IMAGE_ACCEPT =
  '.png,.jpg,.jpeg,.gif,.webp,.bmp,image/png,image/jpeg,image/gif,image/webp,image/bmp';

export const IMAGE_UPLOAD_TYPE_HINT =
  '仅支持 PNG/JPG/GIF/WebP/BMP 图片格式，不支持 SVG';

const SUPPORTED_IMAGE_TYPES = new Set([
  'image/png',
  'image/jpeg',
  'image/gif',
  'image/webp',
  'image/bmp',
]);

/** 与后端图片上传白名单保持一致；服务端仍会按文件内容签名做最终校验。 */
export function isSupportedImageFile(file: Pick<File, 'type'>): boolean {
  return SUPPORTED_IMAGE_TYPES.has(file.type.toLowerCase());
}
