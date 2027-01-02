# keyboard-tauri

`@capacitor/keyboard` 9.0.0 と、`@capacitor/android` 9.0.0 の `SystemBars` の余白の部分を、Tauri 2 のモバイルプラグイン（iOS・Android）に移植するリポジトリ。API は上流と同じ名前・引数・結果・イベント。README・コードのコメント・PR は英語（Tauri コミュニティ向け）。手本は `org-408/admob-tauri`。

- 作業の流れは [docs/WORKFLOW.md](docs/WORKFLOW.md)、上流の追い方は [docs/UPSTREAM.md](docs/UPSTREAM.md)、上流と違う所と理由は [docs/TECH-NOTES.md](docs/TECH-NOTES.md)

## 決まり
- **使う側のアプリがすることは 3 つだけ**: プラグインの登録（と capability）・`tauri.conf.json` の設定・import の替え。OS・Tauri・WebView の版に固有のことは、全部このプラグインの中に置く（2027-01-01 ユーザーの決定。`__tests__/appSurface.test.ts` が試験アプリで見張る）
- 上流のネイティブのコードは、橋渡し以外を変えない。変えた行には `keyboard-tauri` と書く（`__tests__/apiParity.test.ts` が npm の上流と 1 行ずつ比べる）
- 統合点は `develop`。ブランチは `feature/T<Issue番号>-<説明>`。tag は `v<版>`
- 0.1.0 は公開済み（crates.io・npm・tag、2027-01-01）。次の版の公開・tag・リポジトリの公開設定は、ユーザーが決める
- していないことを書かない。「実機で確かめた」「アプリで使用中」は、そうしたあとで書く
