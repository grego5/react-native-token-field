require 'json'

package = JSON.parse(File.read(File.join(__dir__, 'package.json')))

Pod::Spec.new do |s|
  s.name = 'ReactNativeTokenField'
  s.version = package.fetch('version')
  s.summary = 'Native multiline token field for React Native'
  s.homepage = 'https://github.com/grego5/react-native-token-field'
  s.license = { :type => 'MIT', :file => 'LICENSE' }
  s.author = 'React Native Token Field contributors'
  s.source = { :git => 'https://github.com/grego5/react-native-token-field.git', :tag => s.version.to_s }
  s.platforms = { :ios => '16.0' }
  s.swift_version = '5.0'
  s.requires_arc = true
  s.static_framework = true
  s.pod_target_xcconfig = {
    'HEADER_SEARCH_PATHS' => '$(inherited) "$(PODS_TARGET_SRCROOT)/nitrogen/generated/shared/c++" "$(PODS_TARGET_SRCROOT)/nitrogen/generated/ios"'
  }

  s.frameworks = ['UIKit', 'UniformTypeIdentifiers']
  s.dependency 'React-Core'
  s.dependency 'React-Fabric/components/view'

  s.source_files = 'ios/**/*.swift'

  load File.join(__dir__, 'nitrogen/generated/ios/ReactNativeTokenField+autolinking.rb')
  add_nitrogen_files(s)
end
