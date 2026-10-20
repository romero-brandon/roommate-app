export class ApiError extends Error {
  status: number
  code: string

  constructor(status: number, code: string, message: string) {
    super(message)
    this.status = status
    this.code = code
  }
}

export async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const res = await fetch(`/api/v1${path}`, {
    ...options,
    credentials: 'include',
    headers: { 'Content-Type': 'application/json', ...options.headers },
  })

  if (res.status === 204) return undefined as T

  const body = await res.json()
  if (!res.ok) {
    throw new ApiError(res.status, body.error?.code ?? 'Unknown', body.error?.message ?? 'Request failed')
  }
  return body.data as T
}