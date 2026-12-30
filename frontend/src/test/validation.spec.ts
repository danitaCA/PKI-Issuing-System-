import { mount, flushPromises } from '@vue/test-utils'
import { it, expect, vi, beforeEach } from 'vitest'
import ValidationView from '../views/ValidationView.vue'
import { apiClient } from '../api/client'

vi.mock('../api/client', () => ({ apiClient: { post: vi.fn() } }))
beforeEach(() => { vi.resetAllMocks() })

it('submits the selected DNS identity and clears old results on edit', async () => {
  vi.mocked(apiClient.post).mockResolvedValue({ data: { result: 'VALID', reason: 'OK', revocationStatus: 'NOT_REVOKED' } })
  const view = mount(ValidationView)
  const certificatePem = '-----BEGIN CERTIFICATE-----\nAQID\n-----END CERTIFICATE-----'
  await view.get('textarea').setValue(certificatePem)
  await view.get('input').setValue('app.example.org')
  await view.get('form').trigger('submit')
  await flushPromises()
  expect(apiClient.post).toHaveBeenCalledWith('/validation/verify-cert', {certificatePem, purpose:'TLS_SERVER',expectedDns:'app.example.org'})
  expect(view.get('[role=status]').text()).toContain('NOT_REVOKED')
  await view.get('input').setValue('other.example.org')
  expect(view.get('[role=status]').text()).toBe('')
})

it('does not submit an unrelated PEM block', async () => {
  const view = mount(ValidationView)
  await view.get('textarea').setValue('-----BEGIN OTHER-----')
  await view.get('form').trigger('submit')
  expect(apiClient.post).not.toHaveBeenCalled()
  expect(view.text()).toContain('Paste one PEM')
})
