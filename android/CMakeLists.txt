cmake_minimum_required(VERSION 3.22.1)
project(ReactNativeTokenField LANGUAGES CXX)

add_library(ReactNativeTokenField SHARED
  src/main/cpp/OnLoad.cpp
)
target_compile_features(ReactNativeTokenField PRIVATE cxx_std_20)
include(../nitrogen/generated/android/ReactNativeTokenField+autolinking.cmake)
