// Run only against the loopback lab. Keep screenshots under ignored target/.
import assert from 'node:assert/strict'
import fs from 'node:fs'
import path from 'node:path'
import { createRequire } from 'node:module'
const dir=process.env.PKI_FILES
assert.match(path.basename(dir), /^ca-lab-[0-9a-f]{32}$/)
const origin='http://127.0.0.1:13001'
const password=fs.readFileSync(path.join(dir,'grafana_password'),'utf8')
const authorization='Basic '+Buffer.from('admin:'+password).toString('base64')
async function get(route){
  const response=await fetch(origin+route,{headers:{authorization},redirect:'error',signal:AbortSignal.timeout(15000)})
  assert.equal(response.status,200,route)
  return response.json()
}
const dashboard=await get('/api/dashboards/uid/issuing-ops')
console.log('Provisioned panels',dashboard.dashboard.panels.length)
for(const query of ['up{job="issuing-ca"}','count_over_time(up{job="issuing-ca"}[2m])','pki_operation_seconds_count{operation=~"issuance|revocation|ocsp",outcome="ok"}']){
  const result=await get('/api/datasources/proxy/uid/pki-prom/api/v1/query?query='+encodeURIComponent(query))
  assert.equal(result.status,'success')
  assert.ok(result.data.result.length>0,query)
  if(query.startsWith('up')) assert.equal(result.data.result[0].value[1],'1')
  if(query.startsWith('count')) assert.ok(Number(result.data.result[0].value[1])>1)
  if(query.startsWith('pki_')) assert.deepEqual(result.data.result.map(x=>x.metric.operation).sort(),['issuance','ocsp','revocation'])
  console.log(query,result.data.result.map(x=>[x.metric.operation??x.metric.job,x.value]))
}
if(process.argv.includes('--render')){
  const {chromium}=createRequire(path.resolve('backend/target/ui8/package.json'))('playwright-core')
  const browser=await chromium.launch({channel:'chrome',headless:true})
  try{
    const ctx=await browser.newContext({viewport:{width:1600,height:2400}})
    await ctx.route('**/*',route=>route.request().url().startsWith(origin+'/')?route.continue():route.abort())
    const page=await ctx.newPage()
    await page.setExtraHTTPHeaders({authorization})
    await page.goto(origin+dashboard.meta.url+'?from=now-30m&to=now',{waitUntil:'commit',timeout:90000})
    const panels=dashboard.dashboard.panels
    assert.equal(panels.length,10)
    for(const panel of panels) {
      await page.getByText(panel.title,{exact:true}).first().waitFor({timeout:150000})
    }
    // Signals registers the failure counter on the first recorded failure.
    const absent=await get('/api/datasources/proxy/uid/pki-prom/api/v1/query?query='+encodeURIComponent('absent_over_time(pki_failures_total[30m])'))
    assert.equal(absent.status,'success')
    const missing=absent.data.result[0]?.value[1]==='1'
    if(missing) {
      const title=page.getByText('Failures per second',{exact:true}).first()
      await title.locator('xpath=ancestor::*[.//*[normalize-space(text())="No data"]][1]')
        .filter({hasNot:page.locator('canvas')}).waitFor({timeout:60000})
      console.log('Failure series absent over 30m, confirmed No data on the failure panel')
    }
    const expected=missing?9:10
    // Slow hosts can finish drawing long after the first panel title appears.
    try {
      await page.locator('canvas:visible').nth(expected-1).waitFor({timeout:120000})
    } catch (error) {
      console.log('Visible canvases',await page.locator('canvas:visible').count())
      await page.screenshot({path:'backend/target/dashboard-incomplete.png'})
      throw error
    }
    await page.screenshot({path:'backend/target/dashboard8.png'})
    assert.ok(await page.locator('canvas:visible').count()>=expected)
    console.log('Rendered canvases',await page.locator('canvas').count())
  } finally {await browser.close()}
}
