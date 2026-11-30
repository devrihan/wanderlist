import type { CapacitorConfig } from '@capacitor/cli'

const config: CapacitorConfig = {
  appId: 'com.devrihan.wanderlist',
  appName: 'Wanderlist',
  webDir: 'dist',
  backgroundColor: '#F6F1EA',
  android: { allowMixedContent: false },
  plugins: {
    SystemBars: {
      style: 'LIGHT',
      insetsHandling: 'css',
      initialViewportFitValueHint: 'cover',
    },
    LocalNotifications: {
      smallIcon: 'ic_stat_notify',
      iconColor: '#FF4F8B',
    },
  },
}

export default config
