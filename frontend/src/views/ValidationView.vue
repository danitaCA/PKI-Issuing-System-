<script setup lang="ts">
import { ref } from 'vue'
import { apiClient } from '../api/client'

type Verdict = { result: 'VALID' | 'INVALID' | 'INDETERMINATE', reason: string, revocationStatus: string, notAfter?: string }
const pem = ref('')
const purpose = ref('TLS_SERVER')
const dns = ref('')
const busy = ref(false)
const verdict = ref<Verdict>()
const message = ref('')
function clear() { verdict.value = undefined; message.value = '' }
async function verify() {
  clear()
  if (busy.value) return
  const certificatePem = pem.value.trim()
  if (!/^-----BEGIN CERTIFICATE-----[A-Za-z0-9+/=\r\n]+-----END CERTIFICATE-----$/.test(certificatePem)) {
    message.value = 'Paste one PEM certificate. Never include a private key.'
    return
  }
  busy.value = true
  try {
    const response = await apiClient.post<Verdict>('/validation/verify-cert', {
      certificatePem, purpose: purpose.value,
      expectedDns: purpose.value === 'TLS_SERVER' ? dns.value.trim() || undefined : undefined
    })
    verdict.value = response.data
  } catch {
    message.value = 'Validation unavailable. Do not rely on this certificate.'
  } finally { busy.value = false }
}
</script>

<template>
  <section class="validation">
    <h1>Validate certificate</h1>
    <p>Check a leaf certificate against this CA’s trust anchor and current local revocation records.</p>
    <form @submit.prevent="verify" @input="clear">
      <fieldset :disabled="busy">
        <label>Certificate in PEM format
          <textarea v-model="pem" required maxlength="24000" rows="8" spellcheck="false" placeholder="-----BEGIN CERTIFICATE-----" />
        </label>
        <small>Only submit public certificates. Never paste a private key.</small>
        <label>Intended use
          <select v-model="purpose">
            <option value="TLS_SERVER">TLS server</option>
            <option value="TLS_CLIENT">TLS client</option>
            <option value="CODE_SIGNING">Code signing</option>
            <option value="EMAIL">Email protection</option>
          </select>
        </label>
        <label v-if="purpose === 'TLS_SERVER'">Expected DNS name
          <input v-model="dns" required maxlength="253" placeholder="service.example.org" />
        </label>
        <button type="submit">{{ busy ? 'Checking…' : 'Validate certificate' }}</button>
      </fieldset>
    </form>
    <div role="status">
      <p v-if="message">{{ message }}</p>
      <template v-if="verdict">
        <h2>{{ verdict.result }}</h2>
        <p>{{ verdict.reason }} · {{ verdict.revocationStatus }}</p>
        <p v-if="verdict.notAfter">Expires {{ verdict.notAfter }}</p>
      </template>
    </div>
  </section>
</template>

<style scoped>
.validation { max-width: 48rem; margin: 2rem auto; padding: 1.5rem; }
fieldset { border: 0; padding: 0; }
label { display: grid; gap: .45rem; margin: 1rem 0 .4rem; font-weight: 600; }
textarea, input, select { padding: .75rem; border: 1px solid #94a3b8; border-radius: .4rem; width: 100%; box-sizing: border-box; }
button { background: #1555a2; color: white; border: 0; border-radius: .4rem; padding: .8rem 1.2rem; margin-top: 1rem; cursor: pointer; }
button:disabled { opacity: .65; }
</style>
