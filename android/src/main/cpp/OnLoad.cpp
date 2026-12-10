#include <fbjni/fbjni.h>
#include "ReactNativeTokenFieldOnLoad.hpp"

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
  return facebook::jni::initialize(vm, [] {
    margelo::nitro::tokenfield::registerAllNatives();
  });
}
