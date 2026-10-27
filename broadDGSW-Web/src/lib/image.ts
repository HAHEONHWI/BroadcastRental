/** 긴 변 기준 최대 크기. 장비 사진은 화면에 이 정도면 충분하다 */
const MAX_SIDE = 1600
/** 이보다 작고 크기도 작으면 원본 그대로 올린다 */
const KEEP_BYTES = 1024 * 1024
const KEEP_TYPES = ['image/jpeg', 'image/png', 'image/webp']

/**
 * 사진을 올리기 전에 줄여서 JPEG 로 바꾼다. 휴대폰 사진(수 MB, HEIC)도 서버 제한(5MB) 안에 들어가게 하려는 것.
 * 브라우저가 읽지 못하는 형식이면 원본을 돌려주고, 서버가 형식을 확인한다.
 */
export async function shrinkImage(file: File): Promise<File> {
  let bitmap: ImageBitmap
  try {
    bitmap = await createImageBitmap(file, { imageOrientation: 'from-image' })
  } catch {
    return file
  }
  const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height))
  if (scale === 1 && file.size <= KEEP_BYTES && KEEP_TYPES.includes(file.type)) {
    bitmap.close()
    return file
  }
  const canvas = document.createElement('canvas')
  canvas.width = Math.round(bitmap.width * scale)
  canvas.height = Math.round(bitmap.height * scale)
  const ctx = canvas.getContext('2d')!
  // JPEG 는 투명을 못 담으므로 흰 바탕을 깐다
  ctx.fillStyle = '#fff'
  ctx.fillRect(0, 0, canvas.width, canvas.height)
  ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
  bitmap.close()
  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.85))
  return blob ? new File([blob], `${file.name.replace(/\.[^.]+$/, '')}.jpg`, { type: 'image/jpeg' }) : file
}
