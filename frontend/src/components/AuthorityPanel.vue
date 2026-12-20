<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { apiClient } from '../api/client';
import { useAuthStore } from '../stores/auth';

type Issuer = {
  id:number; ca_name:string; subject_dn:string; status:string; algorithm:string;
  certificate_sha256:string; predecessor_id:number; created_at:string; not_after:string;
  key_available:boolean; warning:boolean; key_deadline:string; protection:string;
  declared_at:string; reason:string; crl_current:boolean; issuer_dn:string;
  next_update:string; crl_number:number; leaf_count:number; ocsp_eligible:boolean;
  hsm_key_alias:string; hsm_slot_id:string; last_key_check:string;
};
const auth=useAuthStore();
const can=(role:'ROLE_CA_ADMIN'|'ROLE_SECURITY_OFFICER')=>computed(()=>auth.hasRole(role) && !auth.hasRole('ROLE_AUDITOR'));
const admin=can('ROLE_CA_ADMIN');
const officer=can('ROLE_SECURITY_OFFICER');
const issuers=ref<Issuer[]>([]);
const recovery=ref<{backup_time:string; restored_at:string}>();
const busy=ref(false);
const message=ref('');
const name=ref('');
const dn=ref('');
const algorithm=ref('RSA-3072');
const affected=ref<{id:number;rows:{serial_number:string;status:string}[]}>();
const selected=ref<number>();
const cert=ref('');
const root=ref('');
async function run(action:()=>Promise<void>) {
  if(busy.value) return;
  busy.value=true;
  message.value='';
  try { await action(); }
  catch { message.value='Operation unavailable. Refresh and verify authority state before retrying.'; }
  finally { busy.value=false; }
}
async function load() {
  const {data}=await apiClient.get('/issuers');
  issuers.value=data.issuers;
  recovery.value=data.recovery;
  affected.value=undefined;
}
onMounted(()=>run(load));
function submit(path:string,body:object,question:string) {
  if(!window.confirm(question)) return;
  return run(async()=>{
    await apiClient.post(path,body,{timeout:60000});
    selected.value=undefined;
    cert.value=root.value='';
    await load();
    message.value='Authority state updated.';
  });
}
function activate(c:Issuer) {
  const fingerprint=window.prompt('Enter the SHA-256 fingerprint from the independent ceremony record.')?.replace(/:/g,'').trim().toLowerCase();
  if(!fingerprint || fingerprint!==c.certificate_sha256) {
    message.value='Fingerprint mismatch. Activation cancelled.';
    return;
  }
  submit('/issuers/'+c.id+'/activate',{fingerprint},'Activate '+c.ca_name+' and stop new issuance on the previous authority?');
}
function compromise(c:Issuer) {
  const reason=window.prompt('Enter the incident reference and justification. Omit secrets.')?.trim();
  if(reason) submit('/issuers/'+c.id+'/compromise',{reason},'Permanently disable issuance and status signing for '+c.ca_name+'? Contact the offline root team immediately.');
}
function download(id:number) {
  return run(async()=>{
    const {data}=await apiClient.get('/issuers/'+id+'/csr',{responseType:'text'});
    const link=document.createElement('a');
    link.href=URL.createObjectURL(new Blob([data],{type:'application/pkcs10'}));
    link.download='issuer-'+id+'.csr';
    link.click();
    URL.revokeObjectURL(link.href);
  });
}
function showAffected(id:number) {
  return run(async()=>{ affected.value={id,rows:(await apiClient.get('/issuers/'+id+'/affected')).data}; });
}
</script>

<template>
  <section class="card authorities" aria-label="Issuer lifecycle">
    <header><h3>Issuing authorities</h3><button :disabled="busy" @click="run(load)">Refresh</button></header>
    <p role="status">{{ busy ? 'Checking authority state…' : message }}</p>
    <p v-if="recovery">Last backup attempt {{ recovery.backup_time || 'unrecorded' }} · Last verified recovery {{ recovery.restored_at || 'unrecorded' }} · UTC</p>
    <fieldset :disabled="busy">
      <details v-if="admin">
        <summary>Start a new issuer ceremony</summary>
        <form @submit.prevent="submit('/ca/init',{caName:name,subjectDn:dn,algorithm},'Generate a new non-exportable token key and prepare a CSR?')">
          <label>Name <input v-model.trim="name" maxlength="64" required /></label>
          <label>Subject DN <input v-model.trim="dn" required maxlength="255" placeholder="CN=Issuing CA 2" /></label>
          <select v-model="algorithm" aria-label="Signing key"><option>RSA-3072</option><option>RSA-4096</option></select>
          <button>Generate key and CSR</button>
        </form>
      </details>
      <article v-for="c in issuers" :key="c.id">
        <header><strong>#{{ c.id }} · {{ c.ca_name }}</strong><b>{{ c.status }}</b></header>
        <p v-if="c.warning" role="alert">Key or certificate expiry approaching. Review rollover now.</p>
        <p v-if="c.status==='COMPROMISED'" role="alert">{{ c.declared_at }} · {{ c.reason }} · Signing disabled. Escalate to the offline root team and replace affected certificates.</p>
        <p>{{ c.issuer_dn }} → {{ c.subject_dn }} · Previous issuer {{ c.predecessor_id || 'none' }} · {{ c.leaf_count }} certificates</p>
        <p>{{ c.algorithm }} · {{ c.protection }} · Slot {{ c.hsm_slot_id }} · {{ c.hsm_key_alias }}</p>
        <p>Created {{ c.created_at }} · Key deadline {{ c.key_deadline }} · Key {{ c.key_available?'verified':'unverified' }}</p>
        <p v-if="c.certificate_sha256">Expires {{ c.not_after }} · SHA-256 <code>{{ c.certificate_sha256 }}</code></p>
        <p>CRL {{ c.crl_current?'current':'unavailable' }} · {{ c.crl_number ?? 'unpublished' }} · Next update {{ c.next_update || 'unknown' }} · OCSP {{ c.ocsp_eligible?'eligible':'unavailable' }}</p>
        <button @click="showAffected(c.id)">List affected certificates</button>
        <template v-if="admin && c.status==='PENDING_ROOT_SIGNATURE'">
          <button @click="download(c.id)">Download CSR</button>
          <button @click="selected=c.id">Import signed issuer</button>
          <form v-if="selected===c.id" @submit.prevent="submit('/ca/import-cert',{caId:c.id,certificatePem:cert,rootCertificatePem:root},'Stage this certificate for independent approval?')">
            <label>Signed issuer PEM<textarea v-model.trim="cert" required /></label>
            <label>Public root PEM<textarea v-model.trim="root" required /></label>
            <button>Stage certificate</button>
          </form>
        </template>
        <button v-if="admin && ['INITIALIZING','PENDING_ROOT_SIGNATURE','PENDING_ACTIVATION'].includes(c.status)" @click="submit('/issuers/'+c.id+'/abandon',{},'Permanently abandon this ceremony and retain its key?')">Abandon</button>
        <button v-if="officer && c.status==='PENDING_ACTIVATION'" @click="activate(c)">Approve and activate</button>
        <button v-if="officer && c.status==='RETIRING'" @click="submit('/issuers/'+c.id+'/retire',{},'End status service after all obligations expire?')">Retire</button>
        <button v-if="officer && ['ACTIVE','RETIRING','SUSPENDED','RETIRED','PENDING_ACTIVATION'].includes(c.status)" class="danger" @click="compromise(c)">Declare compromise</button>
        <ul v-if="affected?.id===c.id"><li v-for="row in affected.rows" :key="row.serial_number">{{ row.serial_number }} · {{ row.status }}</li></ul>
      </article>
    </fieldset>
  </section>
</template>

<style scoped>
.authorities { padding:1.25rem; overflow-wrap:anywhere; margin-bottom:1rem }
header,form { display:flex; gap:1rem; flex-wrap:wrap; justify-content:space-between; align-items:center }
fieldset { border:0; padding:0; min-width:0 }
article { border-top:1px solid #8997a855; padding:1rem 0 }
button,input,textarea,select { padding:.55rem; margin:.25rem; border-radius:6px; border:1px solid #8997a8; color:inherit; background:transparent }
button,summary { cursor:pointer; font-weight:600 }
button:hover { background:#7189a526 }
.danger,[role=alert] { color:#df5146 }
p { font-size:.9rem; line-height:1.6 }
</style>