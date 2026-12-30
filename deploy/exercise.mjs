// Isolated development stack only. Never target a configurable remote address.
import https from 'node:https'
import fs from 'node:fs'
import { execFileSync } from 'node:child_process'
import { randomBytes, X509Certificate } from 'node:crypto'
import assert from 'node:assert/strict'
import path from 'node:path'

const dir = process.env.PKI_FILES
assert.match(path.basename(dir), /^ca-lab-[0-9a-f]{32}$/)
process.chdir(dir)
const read = fs.readFileSync
const write = fs.writeFileSync
const openssl = (...args) => execFileSync('C:/Program Files/Git/usr/bin/openssl.exe',args,
  { env: {...process.env, OPENSSL_CONF:path.resolve('lab.cnf')}, stdio:['ignore','pipe','pipe'] })
const identity = {key:read('operator.key'),cert:read('operator.crt')}
function api(route, body, token, operator=true, expected=0) {
  const binary = Buffer.isBuffer(body)
  return new Promise((resolve,reject)=>{
    const req=https.request({
      rejectUnauthorized:true, agent:false, hostname:'127.0.0.1', port:18443, servername:'issuer.example.org', ca:read('tls.crt'),
      ...(operator ? identity : {}), path:'/api/v1/'+route, method:body?'POST':'GET', timeout:30000,
      headers:{'Content-Type':binary?'application/ocsp-request':'application/json',
        ...(token?{Authorization:'Bearer '+token}:{})}
    }, res=>{
      const chunks=[]
      res.on('data',chunk=>chunks.push(chunk))
      res.on('end',()=>{
        const data=Buffer.concat(chunks)
        console.log(new Date().toISOString(),route.split('/')[0],res.statusCode)
        if(expected ? res.statusCode!==expected : Math.floor(res.statusCode/100)!==2)
          return reject(new Error('Unexpected HTTP status'))
        try {resolve(!expected && res.headers['content-type']?.includes('json')?JSON.parse(data):data)}
        catch(e){reject(e)}
      })
    })
    req.on('error',reject)
    req.on('timeout',()=>req.destroy(new Error('Lab timeout')))
    req.end(binary?body:body?JSON.stringify(body):undefined)
  })
}
await api('operations/metrics',null,null,false,404)
await api('admin/users',null,null,false,403)
const issuer=await api('ca/issuer.der',null,null,false)
write('issuer.pem',new X509Certificate(issuer).toString())
const login=async(username,password)=>(await api('auth/login',{username,password})).accessToken
const admin=await login('ca_admin',read('admin','utf8'))
if(process.argv.includes('--health')){
  const {sample,alerts}=await api('operations',null,admin)
  const {state,ready,sampled,conditions,failedCheck,database}=sample
  console.log({state,ready,sampled,conditions,failedCheck,database})
  console.log(alerts.map(x=>[x.source,x.state]))
  process.exit(ready?0:1)
}
const create=async role=>{
  const username='operator'+randomBytes(4).toString('hex')
  const password=randomBytes(20).toString('hex')+'Aa1!'
  await api('admin/users',{username,password,email:username+'@example.org',fullName:'Lab Operator',roles:['ROLE_'+role]},admin)
  return login(username,password)
}
const ee=await create('END_ENTITY')
const ra=await create('RA_OPERATOR')
const name='lab'+randomBytes(4).toString('hex')+'.internal.corp'
openssl('req','-new','-nodes','-newkey','rsa:2048','-subj','/CN='+name,'-addext','subjectAltName=DNS:'+name,'-keyout','leaf.key','-out','leaf.csr')
const {requestId}=await api('enrollment/requests',{csrPem:read('leaf.csr','utf8'),validityDays:30,profileCode:'TLS_SERVER'},ee)
await api('ra/requests/'+requestId+'/approve',{comment:'Lab identity checked'},ra)
const {serialNumber}=await api('ca/requests/'+requestId+'/issue',{},ra)
const leaf='certificates/'+serialNumber
write('leaf.pem',await api(leaf+'/download?format=pem',null,null,false))
openssl('verify','-partial_chain','-CAfile','issuer.pem','leaf.pem')
openssl('ocsp','-issuer','issuer.pem','-cert','leaf.pem','-no_nonce','-reqout','ocsp.req')
async function status(expected){
  write('ocsp.res',await api('ocsp',read('ocsp.req'),null,false))
  const report=openssl('ocsp','-respin','ocsp.res','-issuer','issuer.pem','-cert','leaf.pem','-no_nonce','-partial_chain','-CAfile','issuer.pem','-verify_other','issuer.pem').toString()
  assert.ok(report.includes('leaf.pem: '+expected))
  console.log('OpenSSL verified',expected)
}
const validate = async (result,reason) => {
  const verdict=await api('validation/verify-cert',{certificatePem:read('leaf.pem','utf8'),expectedDns:name},null,false)
  assert.equal(verdict.result,result)
  assert.equal(verdict.reason,reason)
  console.log('Local validation',result,reason)
}
await validate('VALID','OK')
await status('good')
await api(leaf+'/revoke',{reason:'KEY_COMPROMISE',justification:'Isolated lab exercise'},admin)
await status('revoked')
await validate('INVALID','REVOKED')
await new Promise(resolve=>setTimeout(resolve,6000))
write('published.crl',await api('crl/current',null,null,false))
const crl=openssl('crl','-inform','DER','-in','published.crl','-CAfile','issuer.pem','-verify','-noout','-text').toString()
assert.ok(crl.includes(new X509Certificate(read('leaf.pem')).serialNumber))
console.log('CRL contains revoked leaf')
