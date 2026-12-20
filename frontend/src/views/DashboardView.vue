<script setup lang="ts">
import { useAuthStore } from '../stores/auth';
import RoleBadge from '../components/RoleBadge.vue';
import StatusBadge from '../components/StatusBadge.vue';
import OperationsPanel from '../components/OperationsPanel.vue';
const auth=useAuthStore();
</script>

<template>
  <div class="home">
    <header class="glass-panel">
      <div>
        <RoleBadge v-if="auth.primaryRole !== 'GUEST'" :role="auth.primaryRole" />
        <h1>Welcome back, {{ auth.user?.fullName }}</h1>
        <StatusBadge v-if="auth.user" :status="auth.user.status" />
      </div>
      <nav>
        <router-link class="btn btn-primary" to="/certificates">Certificates</router-link>
        <router-link v-if="auth.isCaAdmin" class="btn btn-secondary" to="/admin/users">Manage users</router-link>
        <router-link v-if="auth.isRaOperator" class="btn btn-secondary" to="/ra/queue">Review requests</router-link>
        <router-link class="btn btn-secondary" to="/profile">Identity and permissions</router-link>
      </nav>
    </header>
    <OperationsPanel v-if="auth.hasAnyRole(['ROLE_CA_ADMIN','ROLE_SECURITY_OFFICER','ROLE_AUDITOR'])" />
    <section v-else class="glass-panel">
      <h2>Certificate services</h2>
      <p>Check issued certificates, request progress and renewal options.</p>
      <router-link class="btn btn-primary" to="/enrollment">Enrollment</router-link>
    </section>
  </div>
</template>

<style scoped>
.home { display:grid; gap:1.5rem; min-width:0 }
header,nav { display:flex; align-items:center; justify-content:space-between; gap:.8rem; flex-wrap:wrap }
header,section { padding:1.5rem }
h1 { font-size:1.5rem; margin:.6rem 0 }
p { margin:1rem 0 }
</style>
