# ملاحظات CI

## محاكي أندرويد على ARM — مش ممكن (١٥ ديسمبر ٢٠٢٦)

جرّبنا المسارين، والاتنين فشلوا لسبب مختلف. متضيّعش وقت في إعادة المحاولة.

**١) رنر لينكس ARM (`ubuntu-24.04-arm`)**: الرنر بيجهّز ويشتغل فعلًا، لكن جوجل مش بتنزّل
محاكي أندرويد للينكس arm64 خالص. الفهرس الرسمي بتاعها
(`https://dl.google.com/android/repository/repository2-3.xml`) فيه `emulator-linux_x64`
و `emulator-darwin_x64` و `emulator-darwin_aarch64` و `emulator-windows_x64` وبس.
مفيش `emulator-linux_aarch64`. الجوب بيموت على:

```
Warning: Failed to find package 'emulator'
```

https://github.com/mohamed-ghuniem/ramzi/actions/runs/49475354066

**٢) رنر ماك arm64 (`macos-14`)**: اترفض قبل ما يتخصص له رنر:

```
The configuration 'macos-14-arm64-us-default' is not supported
```

https://github.com/mohamed-ghuniem/ramzi/actions/runs/49475959930

**القرار:** التحقق على جهاز حقيقي بيتم على **Firebase Test Lab**، مش على محاكي ARM في Actions.
المحاكي اللي في `android.yml` بيفضل x86_64 على `ubuntu-latest`، وده اللي شغال فعلًا.
