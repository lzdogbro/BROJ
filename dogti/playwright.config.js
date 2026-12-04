import { defineConfig } from '@playwright/test'
export default defineConfig({
  testDir:'./tests', timeout:60000, workers:1,
  use:{ baseURL:'http://localhost:8070', headless:true, viewport:{width:1360,height:950} },
})
