import { mount,flushPromises } from '@vue/test-utils';
import { it,expect,vi,beforeEach } from 'vitest';
import OperationsPanel from '../components/OperationsPanel.vue';
import { apiClient } from '../api/client';
const roles=new Set<string>();
vi.mock('../stores/auth',()=>({useAuthStore:()=>({hasAnyRole:()=>true,hasRole:(s:string)=>roles.has(s)})}));
vi.mock('../api/client',()=>({apiClient:{get:vi.fn(),post:vi.fn()}}));
const report={sample:{state:'DEGRADED',sampled:new Date().toISOString(),counts:{issued:25,pending:0}},
  alerts:[{id:1,source:'HSM_UNAVAILABLE',state:'OPEN'}],jobs:[],backups:[],exercises:[]};
beforeEach(()=>{vi.clearAllMocks(); roles.clear(); vi.mocked(apiClient.get).mockResolvedValue({data:report});});
it('shows real counts and hides administrative controls for auditors',async()=>{
  roles.add('ROLE_AUDITOR');
  const panel=mount(OperationsPanel);
  await flushPromises();
  expect(panel.text()).toContain('DEGRADED');
  expect(panel.text()).toContain('25');
  expect(panel.text()).not.toContain('Acknowledge');
  panel.unmount();
});
it('acknowledges only the selected alert after confirmation',async()=>{
  const panel=mount(OperationsPanel);
  await flushPromises();
  vi.spyOn(window,'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true);
  vi.mocked(apiClient.post).mockResolvedValue({data:{}});
  const action=panel.findAll('button').find(b=>b.text()==='Acknowledge')!;
  await action.trigger('click');
  expect(apiClient.post).not.toHaveBeenCalled();
  await action.trigger('click');
  await flushPromises();
  expect(apiClient.post).toHaveBeenCalledWith('/operations/alerts/1/acknowledge');
  panel.unmount(); vi.restoreAllMocks();
});
it('marks cached samples stale and disables acknowledgment on refresh failure',async()=>{
  const panel=mount(OperationsPanel);
  await flushPromises();
  vi.mocked(apiClient.get).mockRejectedValueOnce(new Error('offline'));
  await panel.get('button').trigger('click');
  await flushPromises();
  expect(panel.text()).toContain('STALE');
  expect(panel.findAll('button').find(b=>b.text()==='Acknowledge')!.attributes('disabled')).toBeDefined();
  panel.unmount();
});
