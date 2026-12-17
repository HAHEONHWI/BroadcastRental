import assert from 'node:assert/strict'
import test from 'node:test'

globalThis.window = { location: { origin: 'https://rental.example' } }
const { ApiError, bumpAuthEpoch, unwrap } = await import('../src/api/http.ts')

test('a result parsed after an auth transition cannot reach the previous caller', async () => {
  let complete
  const call = new Promise((resolve) => { complete = resolve })
  const result = unwrap(call)
  bumpAuthEpoch()
  complete({ data: { privateRental: 'previous-account' }, response: new Response(null, { status: 200 }) })
  await assert.rejects(result, (error) => error instanceof ApiError && error.code === 'AUTH_CHANGED')
})

test('current auth results and typed API errors keep their original behavior', async () => {
  const data = { privateRental: 'current-account' }
  assert.equal(await unwrap(Promise.resolve({ data, response: new Response(null, { status: 200 }) })), data)
  const expected = new ApiError('AUTH_CHANGED', 'authentication changed')
  await assert.rejects(unwrap(Promise.reject(expected)), (error) => error === expected)
})
