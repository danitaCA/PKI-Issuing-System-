import { mount, flushPromises } from '@vue/test-utils';
import { expect, it, vi, beforeEach } from 'vitest';
import AuthorityPanel from '../components/AuthorityPanel.vue';
import { apiClient } from '../api/client';

const roles=new Set<string>();
vi.mock('../api/client',()=>({apiClient:{get:vi.fn(),post:vi.fn()}}));
vi.mock('../stores/auth',()=>({useAuthStore:()=>({hasRole:(r:string)=>roles.has(r)})}));
beforeEach(()=>{
  roles.clear();
  vi.clearAllMocks();
  vi.mocked(apiClient.get).mockResolvedValue({data:{issuers:[{id:2,ca_name:'Next',predecessor_id:1,status:'PENDING_ACTIVATION',certificate_sha256:'aa'}]}});
});
it('keeps a combined auditor account read only',async()=>{
  roles.add('ROLE_AUDITOR');
  roles.add('ROLE_CA_ADMIN');
  roles.add('ROLE_SECURITY_OFFICER');
  const panel=mount(AuthorityPanel);
  await flushPromises();
  expect(panel.text()).toContain('Previous issuer 1');
  expect(panel.text()).not.toMatch(/Approve|Abandon|Declare compromise|Generate key/);
});
it('blocks fingerprint mismatch and cancellation',async()=>{
  roles.add('ROLE_SECURITY_OFFICER');
  const panel=mount(AuthorityPanel);
  await flushPromises();
  const approve=panel.findAll('button').find(b=>b.text().includes('Approve'))!;
  vi.spyOn(window,'prompt').mockReturnValueOnce('bb').mockReturnValueOnce('aa');
  vi.spyOn(window,'confirm').mockReturnValueOnce(false);
  await approve.trigger('click');
  expect(panel.text()).toContain('Fingerprint mismatch');
  await approve.trigger('click');
  expect(window.confirm).toHaveBeenCalledTimes(1);
  expect(apiClient.post).not.toHaveBeenCalled();
  vi.restoreAllMocks();
});
