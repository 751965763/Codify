<script setup lang="ts">
defineOptions({ name: 'TerminalBlankLayout' });
</script>

<template>
  <div class="terminal-blank-layout">
    <router-view v-slot="{ Component }">
      <component :is="Component" />
    </router-view>
  </div>
</template>

<style scoped>
.terminal-blank-layout {
  width: 100vw;
  height: 100vh;
  overflow: hidden;
}
</style>
