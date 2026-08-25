import { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'com.musicbox.app',
  appName: 'MusicBox Offline Player',
  webDir: 'dist',
  server: {
    androidScheme: 'https'
  },
  plugins: {
    CapacitorSQLite: {
      iosIsEncryption: false,
      iosKeychainPrefix: 'musicbox-db',
      iosBiometric: {
        biometricAuth: false
      },
      androidIsEncryption: false
    }
  }
};

export default config;
