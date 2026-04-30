<template>
  <router-view v-slot="{ Component }">
    <transition name="oa-page" mode="out-in">
      <component :is="Component" />
    </transition>
  </router-view>
</template>
