# رمزي

مساعد محمد على أندرويد. عربي أولاً: الصلاة، والأوراق، والتذكيرات، والصوت.

## البناء

محتاج JDK 17 و Android SDK 36.

```bash
./gradlew assembleDebug
```

الـAPK بيطلع في `app/build/outputs/apk/debug/`.

بناء نسخة الإصدار محتاج مفتاح التوقيع وكلماته من البيئة، مش من الكود:

```bash
export MASAAD_STORE_PASS=...
export MASAAD_KEY_PASS=...
export MASAAD_STORE_FILE=/path/to/masaad-release.jks
./gradlew assembleRelease
```

## الاختبار الآلي

`.github/workflows/android.yml` بيشتغل على كل دفعة إلى `main`:

1. يبني `assembleDebug` بـJDK 17.
2. يقلع محاكي أندرويد ١٦ (API 36، x86_64) على رنر جيتهاب.
3. يركّب الـAPK، يفتح التطبيق، يستنى، ويصوّر الشاشة بـ`adb exec-out screencap`.
4. يرفع الـAPK والصورة والـlogcat كـartifacts.

لو التطبيق وقع عند الفتح، الخطوة بتفشل والـlogcat هو اللي بيتقرا منه السبب.

## اللي مش في المستودع

مفاتيح التوقيع، `local.properties`، ومخرجات البناء. شوف `.gitignore`.
