# React Native Token Field

Start with the [docs index](docs/README.md). Read the [architecture](docs/architecture.md) before changing a boundary between React and native code. Use the [validation guide](docs/validation.md) to choose checks for the paths you change.

## Repository map

| Directory | Responsibility |
| --- | --- |
| `src/` | Public React/TypeScript API and Nitrogen specs |
| `ios/` | iOS `UITextView` token field, pill attachments, selection, and clipboard |
| `android/` | Android `EditText` token field, `TokenSpan` pills, selection, and clipboard |
| `nitrogen/generated/` | Generated Nitro bindings and autolinking (never edit by hand) |
| `example/` | Expo development app (`TextTemplateEditor` demo and test controls) |
| `lab/` | Validation harnesses and local outputs |

## Working rules

- Use React Native Token Field as the project name. The package manifest declares `@grego5/react-native-token-field`. Nitro Modules is the binding layer and Nitrogen generates it.
- Native code owns the live document while the view is mounted. The field is uncontrolled (`defaultValue` is read once; mutations go through methods; `onChange` observes changes).
- Edit `src/*.nitro.ts` and `nitro.json` as needed for binding changes, then run `npm run nitrogen`. Keep generated files in sync with the specs and never edit files under `nitrogen/generated/` by hand. Check both native platforms when changing a shared spec.
- Update the relevant docs when changing public behavior or architecture. Keep validation harnesses and local outputs in `lab/`. Preserve the [license](LICENSE) and applicable notices.
- Refresh the installed local package in `example/` before testing changed code. Report build checks separately from on-device or simulator checks.
- Commit or push only when requested.
