import { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'com.musicbox.app',
  appName: 'MusicBox Offline Player',
  webDir: 'dist',
  server: {
    androidScheme: 'http',
    cleartext: true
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
