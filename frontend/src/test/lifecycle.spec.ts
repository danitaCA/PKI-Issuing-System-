import { mount, flushPromises } from '@vue/test-utils';
import { expect, it, vi } from 'vitest';
import LifecyclePanel from '../components/LifecyclePanel.vue';
import { apiClient } from '../api/client';
vi.mock('../api/client', () => ({apiClient:{post:vi.fn()}}));
const cert = {serialNumber:'01',profileCode:'TLS_SERVER',status:'ACTIVE'} as any;
it('offers owners renewal only and submits the new CSR', async () => {
  vi.mocked(apiClient.post).mockResolvedValue({data:{requestId:7}});
  const view = mount(LifecyclePanel,{props:{cert,owner:true,manager:false}});
  expect(view.find('select').exists()).toBe(false);
  await view.get('textarea').setValue('csr');
  await view.get('form').trigger('submit');
  await flushPromises();
  expect(apiClient.post).toHaveBeenCalledWith('/certificates/01/renew',{csrPem:'csr',profileCode:'TLS_SERVER'});
  expect(view.text()).toContain('RA review');
});
it('requires confirmation before permanent revocation',async () => {
  vi.clearAllMocks();
  vi.spyOn(window,'confirm').mockReturnValueOnce(false);
  const view = mount(LifecyclePanel,{props:{cert,owner:false,manager:true}});
  expect(view.find('textarea').exists()).toBe(false);
  await view.get('form').trigger('submit');
  expect(apiClient.post).not.toHaveBeenCalled();
  await view.setProps({cert:{...cert,status:'REVOKED'}});
  expect(view.find('form').exists()).toBe(false);
});
