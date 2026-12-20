<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { apiClient } from '../api/client';
import { useAuthStore } from '../stores/auth';

type Issuer={id:number; ca_name:string; status:string; keyAvailable?:boolean; crl?:string; remainingSeconds?:number; ocsp?:string};
type Sample={state:string; sampled?:string; ready?:boolean; database?:string; hsm?:string; audit?:string;
  counts?:Record<string,number>; issuers?:Issuer[]; checkpoint?:{sequence:number; pending:number}};
type Report={sample:Sample;
  alerts:{id:number; source:string; severity:string; state:string; opened_at:string}[];
  backups:{started_at:string; verified_at:string; result:string; retain_until:string}[];
  exercises:{completed_at:string; outcome:string}[];
  jobs:{name:string; last_success:string; failures:number}[]};
const auth=useAuthStore();
const manage=computed(()=>auth.hasAnyRole(['ROLE_CA_ADMIN','ROLE_SECURITY_OFFICER']) && !auth.hasRole('ROLE_AUDITOR'));
const data=ref<Report>();
const loading=ref(false);
const error=ref('');
const message=ref('');
const now=ref(Date.now());
const s=computed(()=>data.value?.sample);
const state=computed(()=>{
  if(error.value) return data.value?'STALE':'UNAVAILABLE';
  if(s.value?.sampled && now.value-Date.parse(s.value.sampled)>90000) return 'STALE';
  return s.value?.state ?? 'UNKNOWN';
});
const cards=['issued','active','revoked','expired','enrollment','pending','journal'];
const seconds=(n?:number)=>n===undefined || n<0?'Unknown':n<60?n+' s':Math.floor(n/60)+' min';
async function load(action?:string) {
  if(loading.value) return;
  loading.value=true;
  error.value='';
  try {
    if(action) {
      const response=await apiClient.post(action);
      message.value=response.data?.status?'Audit check · '+response.data.status:'Acknowledged. The condition stays active until recovery.';
    }
    data.value=(await apiClient.get<Report>('/operations')).data;
    now.value=Date.now();
  } catch {
    error.value='Could not complete the operation. Previously displayed readings may be stale.';
  } finally { loading.value=false; }
}
function acknowledge(id:number) {
  if(window.confirm('Acknowledge this alert? This records your identity and leaves the condition open.'))
    load('/operations/alerts/'+id+'/acknowledge');
}
let timer:number;
onMounted(()=>{ load(); timer=window.setInterval(()=>{now.value=Date.now(); load();},30000); });
onUnmounted(()=>window.clearInterval(timer));
</script>

<template>
  <section class="ops glass-panel" aria-label="PKI operations">
    <header>
      <div><h2>PKI operations</h2><small>{{ s?.sampled ? 'Sampled '+new Date(s.sampled).toUTCString() : 'Awaiting a sample' }}</small></div>
      <b :class="{warn:state!=='HEALTHY'}">{{ state }}</b>
      <button :disabled="loading" @click="load()">{{ loading?'Refreshing…':'Refresh' }}</button>
    </header>
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-if="message" role="status">{{ message }}</p>
    <template v-if="data && s">
      <div class="tiles">
        <div v-for="key in cards" :key="key"><small>{{ key==='journal'?'Unreconciled':key==='pending'?'Awaiting approval':key }}</small><strong>{{ s.counts?.[key] ?? '—' }}</strong></div>
      </div>
      <p>Database {{ s.database ?? 'UNKNOWN' }} · HSM {{ s.hsm ?? 'UNKNOWN' }} · Issuance {{ state==='STALE' || s.ready===undefined?'unknown':s.ready?'ready':'unavailable' }}</p>
      <h3>Issuer services</h3>
      <div class="scroll">
        <table><thead><tr><th>Authority</th><th>Lifecycle</th><th>Key</th><th>CRL</th><th>Time left</th><th>OCSP</th></tr></thead>
          <tbody><tr v-for="i in s.issuers" :key="i.id">
            <td>{{ i.ca_name }}</td><td>{{ i.status }}</td><td>{{ i.keyAvailable===undefined?'—':i.keyAvailable?'Available':'Missing' }}</td>
            <td>{{ i.crl ?? '—' }}</td><td>{{ i.remainingSeconds!==undefined && i.remainingSeconds<=0?'Expired':seconds(i.remainingSeconds) }}</td><td>{{ i.ocsp ?? '—' }}</td>
          </tr></tbody>
        </table>
      </div>
      <p>Oldest unpublished revocation · {{ seconds(s.counts?.['propagation.seconds']) }}</p>
      <h3>Operational alerts</h3>
      <p v-if="!data.alerts.length">No recorded alerts</p>
      <div v-for="a in data.alerts" :key="a.id" class="line">
        <div><b :class="{warn:a.state!=='RESOLVED'}">{{ a.source.split('_').join(' ') }}</b><br><small>{{ a.severity }} · {{ a.opened_at }} UTC</small></div>
        <span>{{ a.state }}</span>
        <button v-if="manage && a.state==='OPEN'" :disabled="loading || state==='STALE'" @click="acknowledge(a.id)">Acknowledge</button>
      </div>
      <h3>Evidence and recovery</h3>
      <div class="line">Audit · {{ s.audit ?? 'UNKNOWN' }} <span v-if="s.checkpoint">Seal {{ s.checkpoint.sequence }} · {{ s.checkpoint.pending }} unsealed</span>
        <button :disabled="loading" @click="load('/operations/verify')">Verify audit</button>
      </div>
      <p>Newest verified snapshot age · {{ seconds(s.counts?.['backup.age.seconds']) }}</p>
      <details><summary>Backup history and recovery exercises</summary>
        <p v-for="b in data.backups" :key="b.started_at">{{ b.started_at }} UTC · {{ b.result }} · Retain until {{ b.retain_until }} UTC</p>
        <p v-for="d in data.exercises" :key="d.completed_at">{{ d.completed_at }} UTC · Recovery {{ d.outcome }}</p>
        <p v-if="!data.exercises.length && !data.backups.length">No recorded backups or exercises</p>
      </details>
      <h3>Scheduled jobs</h3>
      <p v-for="j in data.jobs" :key="j.name">{{ j.name }} · Last success {{ j.last_success || 'unknown' }} · {{ j.failures }} consecutive failures</p>
    </template>
  </section>
</template>

<style scoped>
.ops { padding:clamp(1rem,3vw,2rem); min-width:0; overflow-wrap:anywhere }
header,.line { display:flex; gap:1rem; flex-wrap:wrap; justify-content:space-between; align-items:center }
.line,td,th { padding:.75rem 0; border-bottom:1px solid #8997a840 }
.tiles { display:grid; grid-template-columns:repeat(auto-fit,minmax(120px,1fr)); gap:.65rem; margin:1.5rem 0 }
.tiles div { background:#8899bb16; padding:.8rem; border-radius:.6rem; text-transform:capitalize }
strong { display:block; font-size:1.6rem; font-variant-numeric:tabular-nums }
small { opacity:.8 }
h3 { margin:1.65rem 0 .45rem }
p { margin:.75rem 0; font-size:.9rem }
.warn,[role=alert] { color:#df8738 }
button,summary { cursor:pointer }
button { color:inherit; background:#8493b419; padding:.6rem .85rem; border:1px solid #8997a8; border-radius:.45rem }
button:disabled { opacity:.6; cursor:wait }
.scroll { overflow-x:auto }
table { border-collapse:collapse; width:100%; text-align:left; font-size:.9rem }
td,th { padding-right:1rem; white-space:nowrap }
</style>
