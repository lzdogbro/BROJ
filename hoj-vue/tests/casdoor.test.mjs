import test from 'node:test'
import assert from 'node:assert/strict'
import { consumeCasdoorCallback } from '../src/common/casdoor.js'
function store(destination = '/home') {
  let value = JSON.stringify({ state: 'browser-state', destination })
  return { getItem: () => value, removeItem: () => { value = null } }
}
test('accepts a callback once, restores only a local route', () => {
  const storage = store('/admin')
  assert.deepEqual(consumeCasdoorCallback('?code=abc&state=browser-state', storage), {
    code: 'abc', state: 'browser-state', destination: '/admin',
  })
  assert.throws(() => consumeCasdoorCallback('?code=abc&state=browser-state', storage))
})
test('rejects substituted state and cancelled authorization', () => {
  assert.throws(() => consumeCasdoorCallback('?code=abc&state=attacker', store()))
  assert.throws(() => consumeCasdoorCallback('?error=access_denied&state=browser-state', store()))
})
test('does not redirect to attacker origins or replay callback routes', () => {
  for (const url of ['https://evil.test', '//evil.test', '/\\evil.test', '/auth/callback?code=old']) {
    assert.equal(consumeCasdoorCallback('?code=abc&state=browser-state', store(url)).destination, '/home')
  }
})
