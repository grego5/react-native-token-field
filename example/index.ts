import { registerRootComponent } from 'expo';
import { StrictMode, createElement } from 'react';
import App from './App';

function Root() {
  return createElement(StrictMode, null, createElement(App));
}

registerRootComponent(Root);
