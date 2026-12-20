<script setup lang="ts">
import { ref } from 'vue';
import { apiClient } from '../api/client';
import type { CertificateResponse } from '../api/certificates';

const props = defineProps<{cert: CertificateResponse; manager: boolean; owner: boolean}>();
const emit = defineEmits(['changed']);
const reason = ref('');
const justification = ref('');
const csr = ref('');
const message = ref('');
const pending = ref(false);
const reasons = ['UNSPECIFIED','KEY_COMPROMISE','AFFILIATION_CHANGED','SUPERSEDED','CESSATION_OF_OPERATION','PRIVILEGE_WITHDRAWN'];
async function submit(action: 'renew'|'revoke') {
  const cert = props.cert;
  if (pending.value || (action === 'revoke' && !window.confirm('Permanently revoke certificate ' + cert.serialNumber + '?'))) return;
  pending.value = true;
  try {
    const body = action === 'renew' ? {profileCode:cert.profileCode, csrPem:csr.value}
      : {reason:reason.value, justification:justification.value};
    const {data} = await apiClient.post('/certificates/' + cert.serialNumber + '/' + action, body);
    message.value = action === 'renew' ? 'Request ' + data.requestId + ' submitted for RA review.' : 'Revoked. Publish a fresh CRL.';
    csr.value = '';
    emit('changed');
  } catch { message.value = 'Operation failed. Refresh the record and check permissions and policy.'; }
  finally { pending.value = false; }
}
</script>

<template>
  <section>
    <strong>{{ cert.status }}</strong>
    <p v-if="cert.revokedAt">{{ cert.revocationReason }} · {{ cert.revokedAt }} UTC</p>
    <p v-if="cert.renewedFromSerial">Renewed from {{ cert.renewedFromSerial }}</p>
    <p v-if="cert.renewedToSerial">Renewed to {{ cert.renewedToSerial }}</p>
    <form v-if="cert.status === 'ACTIVE' && manager" @submit.prevent="submit('revoke')">
      <label>Permanent revocation reason
        <select class="form-select" required v-model="reason">
          <option value="">Select reason</option>
          <option v-for="r in reasons" :key="r">{{ r }}</option>
        </select>
      </label>
      <label>Justification<input class="form-input" required maxlength="1000" v-model.trim="justification"></label>
      <button class="btn btn-outline" :disabled="pending">Revoke certificate</button>
    </form>
    <form v-if="cert.status === 'ACTIVE' && owner && !cert.renewedToSerial" @submit.prevent="submit('renew')">
      <label>New key CSR with unchanged subject and SANs
        <textarea class="form-input" required maxlength="16384" v-model="csr" placeholder="-----BEGIN CERTIFICATE REQUEST-----"></textarea>
      </label>
      <button class="btn btn-primary" :disabled="pending">Request renewal</button>
    </form>
    <p role="status">{{ message }}</p>
  </section>
</template>
