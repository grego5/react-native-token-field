module.exports = {
  dependency: {
    platforms: {
      android: {
        packageImportPath: 'import com.margelo.nitro.tokenfield.ReactNativeTokenFieldPackage;',
        packageInstance: 'new ReactNativeTokenFieldPackage()',
      },
      ios: { podspecPath: 'ReactNativeTokenField.podspec' },
    },
  },
};
