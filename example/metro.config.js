const path = require('node:path')
const { getDefaultConfig } = require('expo/metro-config')

const projectRoot = __dirname
const workspaceRoot = path.resolve(projectRoot, '..')
const config = getDefaultConfig(projectRoot)

// Block the repository root's node_modules so the linked library resolves
// React, React Native, and Nitro from example/node_modules, while keeping
// hierarchical lookup enabled for nested packages under example/node_modules.
const rootNodeModulesParts = path
  .join(workspaceRoot, 'node_modules')
  .split(path.sep)
  .map((part) => part.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'))
const rootNodeModulesPattern = new RegExp(
  `^${rootNodeModulesParts.join('[\\\\/]')}[\\\\/].*`,
)

config.watchFolders = [workspaceRoot]
config.resolver.nodeModulesPaths = [path.join(projectRoot, 'node_modules')]
config.resolver.blockList = [
  ...(Array.isArray(config.resolver.blockList)
    ? config.resolver.blockList
    : config.resolver.blockList
      ? [config.resolver.blockList]
      : []),
  rootNodeModulesPattern,
]

module.exports = config
