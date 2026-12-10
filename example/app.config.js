module.exports = {
  name: 'Token Field Example',
  slug: 'react-native-token-field-example',
  android: {
    package: 'com.tokenfield.example',
    scheme: 'com.tokenfield.example',
  },
  ios: {
    bundleIdentifier: 'com.tokenfield.example',
  },
  plugins: [
    ['expo-build-properties', { android: { cmakeVersion: '4.1.2' } }],
  ],
};
