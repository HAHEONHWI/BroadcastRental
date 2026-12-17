import createClient, { type Middleware } from 'openapi-fetch'
import type { paths } from './schema'

/*
 * 실제 백엔드 호출. 타입은 Swagger 명세에서 생성한다 (npm run gen:api → schema.d.ts).
 * 세션 쿠키로 인증하므로 GET 이외 요청에는 XSRF-TOKEN 쿠키 값을 X-XSRF-TOKEN 헤더로 돌려보낸다.
 */

export class ApiError extends Error {
  readonly code: string
  readonly status: number
  constructor(code: string, message: string, status = 0) {
    super(message)
    this.code = code
    this.status = status
  }
}

/** 서버 에러 형식: ProblemDetail + code (+ 입력 검증 실패 시 fields) */
interface Problem {
  code?: string
  detail?: string
  fields?: Record<string, string>
}

const readCookie = (name: string) => {
  const hit = document.cookie.split('; ').find((c) => c.startsWith(`${name}=`))
  return hit ? decodeURIComponent(hit.slice(name.length + 1)) : undefined
}

let onUnauthorized: () => void = () => {}
/** 로그인이 풀린 채로 보호된 API를 부르면(401) 호출된다. AppContext가 로그인 창을 띄운다. */
export const setUnauthorizedHandler = (fn: () => void) => {
  onUnauthorized = fn
}

// 로그인·로그아웃할 때마다 바뀌는 번호. 이전 로그인 상태에서 보낸 요청의 401은 세션 만료로 보지 않는다
let authEpoch = 0
export const getAuthEpoch = () => authEpoch
export const ensureAuthEpoch = (epoch: number | undefined) => {
  if (epoch !== authEpoch) throw new ApiError('AUTH_CHANGED', '로그인 상태가 변경되어 이전 요청을 취소했습니다.')
}
const sentEpoch = new WeakMap<Request, number>()
export const bumpAuthEpoch = () => {
  authEpoch++
}

const SAFE = ['GET', 'HEAD', 'OPTIONS']
// 401이 정상 응답인 요청: 로그인 여부 확인, 로그인 실패
const AUTH_PROBES = ['/api/me', '/api/auth/login']

const middleware: Middleware = {
  async onRequest({ request }) {
    sentEpoch.set(request, authEpoch)
    if (SAFE.includes(request.method)) return request
    // 첫 화면에서 아직 쿠키를 못 받았으면 GET 하나로 받아 온다
    if (!readCookie('XSRF-TOKEN')) await fetch('/api/departments')
    ensureAuthEpoch(sentEpoch.get(request))
    const token = readCookie('XSRF-TOKEN')
    if (token) request.headers.set('X-XSRF-TOKEN', token)
    return request
  },
  onResponse({ request, response }) {
    ensureAuthEpoch(sentEpoch.get(request))
    if (response.status === 401 && !AUTH_PROBES.includes(new URL(request.url).pathname)) onUnauthorized()
    return response
  },
}

export const http = createClient<paths>({ baseUrl: window.location.origin })
http.use(middleware)

/** openapi-fetch 결과에서 data를 꺼내고, 실패면 ApiError를 던진다 */
export async function unwrap<T>(call: Promise<{ data?: T; error?: unknown; response: Response }>): Promise<T> {
  const epoch = authEpoch
  let result: Awaited<typeof call>
  try {
    result = await call
  } catch (error) {
    ensureAuthEpoch(epoch)
    if (error instanceof ApiError) throw error
    throw new ApiError('NETWORK', '서버에 연결할 수 없습니다. 잠시 후 다시 시도하세요.')
  }
  // openapi-fetch parses the body after response middleware, so check again after that await.
  ensureAuthEpoch(epoch)
  const { data, error, response } = result
  if (!response.ok) {
    const p = (error ?? {}) as Problem
    const fieldMessage = p.fields ? Object.values(p.fields)[0] : undefined
    throw new ApiError(p.code ?? `HTTP_${response.status}`, fieldMessage ?? p.detail ?? '요청을 처리하지 못했습니다.', response.status)
  }
  return data as T
}
