<script setup>
defineProps({
  to: { type: [String, Object], default: '' },
  text: { type: String, default: '' },
  arrow: { type: String, default: 'none' },
  variant: { type: String, default: 'default' },
})
const emit = defineEmits(['click'])
function onClick(e) { emit('click', e) }
</script>

<template>
  <router-link v-if="to" :to="to" class="pill-btn" :class="variant" @click="onClick">
    <svg v-if="arrow === 'left'" class="p-arrow" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d="M19 12H5M11 18l-6-6 6-6" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>
    </svg>
    <span>{{ text }}</span>
    <svg v-if="arrow === 'right'" class="p-arrow" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d="M5 12h14M13 6l6 6-6 6" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>
    </svg>
  </router-link>
  <button v-else type="button" class="pill-btn" :class="variant" @click="onClick">
    <svg v-if="arrow === 'left'" class="p-arrow" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d="M19 12H5M11 18l-6-6 6-6" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>
    </svg>
    <span>{{ text }}</span>
    <svg v-if="arrow === 'right'" class="p-arrow" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d="M5 12h14M13 6l6 6-6 6" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>
    </svg>
  </button>
</template>

<style scoped>
.pill-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 14px;
  border-radius: 999px;
  font-size: 14px;
  font-weight: 500;
  color: #667eea;
  background: rgba(102, 126, 234, 0.1);
  text-decoration: none;
  border: none;
  cursor: pointer;
  transition: all 0.25s ease;
  white-space: nowrap;
  font-family: inherit;
}
.pill-btn:hover {
  color: #fff;
  background: var(--primary-gradient);
  box-shadow: 0 4px 12px rgba(102, 126, 234, 0.35);
}
.pill-btn.danger {
  color: #f5576c;
  background: rgba(245, 87, 108, 0.1);
}
.pill-btn.danger:hover {
  color: #fff;
  background: linear-gradient(135deg, #ff6b6b, #f5576c);
  box-shadow: 0 4px 12px rgba(245, 87, 108, 0.35);
}
.p-arrow {
  width: 15px;
  height: 15px;
  flex-shrink: 0;
}
.pill-btn:focus-visible {
  outline: 2px solid #667eea;
  outline-offset: 2px;
}
.pill-btn.danger:focus-visible {
  outline-color: #f5576c;
}
</style>