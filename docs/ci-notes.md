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

## تحديث التطبيق من Releases — والحاجة اللي بتخربها

`releases/latest/download/<asset>` **مش ملف مباشر**. هو تحويل (302) على CDN بتاع جيت هاب،
والـCDN بيشيل الـquery string قبل التحويل. اتأكدنا من ده:

```
GET .../releases/latest/download/ramzi-debug.apk          -> 302 -> .../releases/download/v2.0.1/ramzi-debug.apk
GET .../releases/latest/download/ramzi-debug.apk?v=999    -> 302 -> نفس العنوان بالظبط، بدون ?v=999
```

يعني مفيش طريقة تكسر الكاش بـ`?v=`. التطبيق ممكن يطلب آخر نسخة ويستلم الـAPK القديم من الكاش
ومايحدّثش وهو ساكت.

**القاعدة:**
1. **Releases API هي المصدر الأساسي**: `https://api.github.com/repos/mohamed-ghuniem/ramzi/releases/latest`
   بترجّع `tag_name` والأصول، ومعه `latest.json` اللي فيه `versionCode` و`sha256`.
2. **`latest.json` هو اللي التطبيق بيقراه**: `https://github.com/mohamed-ghuniem/ramzi/releases/latest/download/latest.json`
3. **التحقق من الـsha256 قبل التسطيب إجباري**. لو البصمة مش مطابقة، التطبيق يرفض الملف ويجرّب
   الـAPI بدل ما يسطّب حاجة غلط.

## Firebase Test Lab من غير مفتاح محفوظ — OIDC مع جوجل كلاود

بدل ما نحفظ service account key في الأسرار، جيت هاب بيطلّع توكن قصير العمر وجوجل بتثق فيه
عبر Workload Identity Federation. مفيش مفتاح ثابت ينسرق.

### اللي لازم يكون موجود على جوجل (مرة واحدة، مشروع على خطة Blaze)

```bash
PROJECT_ID=اسم-المشروع
PROJECT_NUMBER=$(gcloud projects describe $PROJECT_ID --format='value(projectNumber)')

# 1) Pool
gcloud iam workload-identity-pools create github --location=global --project=$PROJECT_ID

# 2) Provider من نوع OIDC، مربوط بالمستودع بالظبط
gcloud iam workload-identity-pools providers create-oidc github-actions \
  --location=global --workload-identity-pool=github --project=$PROJECT_ID \
  --issuer-uri="https://token.actions.githubusercontent.com" \
  --attribute-mapping="google.subject=assertion.sub,attribute.repository=assertion.repository" \
  --attribute-condition="assertion.repository == 'mohamed-ghuniem/ramzi'"

# 3) Service Account
gcloud iam service-accounts create testlab-runner --project=$PROJECT_ID

# 4) الـpool بس هو اللي يقدر يلبس الـSA، ومستودعنا بس
gcloud iam service-accounts add-iam-policy-binding \
  testlab-runner@$PROJECT_ID.iam.gserviceaccount.com \
  --project=$PROJECT_ID --role=roles/iam.workloadIdentityUser \
  --member="principalSet://iam.googleapis.com/projects/$PROJECT_NUMBER/locations/global/workloadIdentityPools/github/attribute.repository/mohamed-ghuniem/ramzi"

# 5) صلاحية Test Lab
gcloud projects add-iam-policy-binding $PROJECT_ID \
  --member="serviceAccount:testlab-runner@$PROJECT_ID.iam.gserviceaccount.com" \
  --role=roles/firebase.testlab.admin
```

### اللي بيتكتب في الـworkflow

```yaml
permissions:
  contents: read
  id-token: write          # ده اللي بيخلي جيت هاب يطلّع التوكن

steps:
  - uses: google-github-actions/auth@v2
    with:
      workload_identity_provider: projects/PROJECT_NUMBER/locations/global/workloadIdentityPools/github/providers/github-actions
      service_account: testlab-runner@PROJECT_ID.iam.gserviceaccount.com
```

بعد كده `gcloud firebase test android run` بيشتغل من غير أي مفتاح محفوظ.

## حدود جيت هاب اللي بنينا عليها (متحقَّق منها من التوثيق)

- **6 ساعات** أقصى مدة للجوب الواحد. لو وصلها بيتقتل وبيفشل.
- **20 جوب متزامن** على خطة Free للرنرات المستضافة (منهم 5 ماك كحد أقصى). الرقم للخطة كلها مش للمستودع.
- **Releases**: 1000 أصل في الإصدار الواحد، وكل ملف أقل من **2 جيجا**، ومفيش حد لحجم الإصدار الكلي
  ولا لاستهلاك النطاق. الأصول بتتنزّل من غير تسجيل دخول على المستودعات العامة.

## رنر على تليفون أندرويد — ليه مش على مستودع عام

فيه مسارين موثّقين، والاتنين من غير روت:

- `m96-chan/DroidRunner` — APK بيشغّل رنر مستضاف على الجهاز نفسه، أندرويد 9+ / arm64، من غير Termux.
- `mission-kit/mini-runner` — Termux + `proot-distro` أوبونتو بيشغّل `actions-runner` لينكس arm64 الرسمي.
  الـproot مش اختياري: ملفات الرنر glibc ولينكر أندرويد bionic، فمش بتقلع على طول.

### الخطر الحقيقي

توثيق جيت هاب نفسه بيقول:
«self-hosted runners should almost never be used for public repositories on GitHub, because any user
can open pull requests against the repository and compromise the environment.»
مستودعنا عام، يعني أي حد يعمل fork ويعمل PR ممكن يوصل لكود بيشتغل على تليفون البيت.

### الإعداد اللي بيقلل الخطر: Settings → Actions → General

القسم اسمه «Approval for running fork pull request workflows from contributors»، وفيه تلات اختيارات:

1. Require approval for first-time contributors who are new to GitHub
2. Require approval for first-time contributors ← **ده المتسجل عندنا دلوقتي**
3. Require approval for all external contributors

**التاني مش كفاية**: أول ما يتقبل من مساهم كوميت مرة واحدة، أي PR جديد منه بيشتغل من غير موافقة.
لو الرنر هيبقى على تليفون، لازم التالت على الأقل، ومحدش يدوس موافقة على PR مش مفهوم.

### هل ينفع نمنع الرنر من استقبال PR؟

مفيش فلتر أحداث على الرنر نفسه: بياخد أي جوب الـworkflow يبعتهوله. التحكم الحقيقي في `on:` بتاع
الـworkflow — خلي الجوب اللي على الرنر في workflow بيتشغّل بـ`workflow_dispatch` و`push` على `main`
بس، وماتحطش `pull_request` فيه. مجموعات الرنرات (runner groups) بتحدد المستودعات، مش الأحداث.

### الحكم

رنر على تليفون + مستودع عام = تركيبة مش آمنة من غير بوابات. البديل: Firebase Test Lab،
أو مستودع خاص لو المطلوب إن الرنر يبقى على تليفونه.

## الإصدارات مقفولة (release immutability)

اتفعّلت من Settings → Releases → «Enable release immutability». معناها: أصول أي إصدار **جديد**
مش هينفع تتعدل أو تتشال، والتاج مش هيتحرك ولا يتمسح، وجيت هاب بيطلّع شهادة توقيع (Sigstore)
تقدر تتأكد منها بـ`gh release verify <tag>` و`gh release verify-asset <tag> <path>`.

ده بيكمّل سلسلة التحديث الذاتي: الـ`sha256` في `latest.json` بيثبت إن الملف هو اللي نشرناه،
والقفل بيثبت إن اللي نشرناه مستحيل يتغير بعد كده.

**ملحوظة:** القفل بيسري على الإصدارات الجديدة بس. `v2.0.1` اللي اتنشر قبل التفعيل بيفضل قابل للتعديل.

## عقد التحديث الذاتي (latest.json) — نسخة 2

**رقم واحد بس للنسخة، ومقروء من الـAPK نفسه.** `versionCode` في `latest.json` بيتقرا من الـAPK
بـ`aapt2 dump badging` بعد البناء، مش من الكود. يعني مستحيل يخالف اللي جوه الملف.

**إزاي الرقم بيكبر لوحده:** `RAMZI_VERSION_CODE = VERSION_CODE_BASE + github.run_number`،
والـ`VERSION_CODE_BASE` في أول `release.yml` (دلوقتي 1000). الـworkflow بيختم الرقم جوه الـAPK،
وبعدين بيتأكد إن اللي جوه الـAPK = المتوقع، ولو مش كده **البناء بيفشل** بدل ما ينشر رقم غلط.

عشان ده يشتغل، `app/build.gradle.kts` لازم يقرا المتغير:

```kotlin
versionCode = System.getenv("RAMZI_VERSION_CODE")?.toIntOrNull() ?: 8
```

**مهم:** لو المهندس رجّع السطر ده لـ`versionCode = 8`، الـrelease هيفشل بخطأ واضح
(«رقم النسخة جوه الـAPK هو 8 والمتوقع 1002»). ده مقصود، مش عيب.

### الحقول

| حقل | معناه |
|---|---|
| `versionCode` | **الرقم الوحيد اللي التطبيق يقارن بيه** `PackageInfo.versionCode`. مقروء من الـAPK. |
| `versionName` | من الـAPK نفسه. |
| `apkPackageName` | حزمة الـAPK اللي اتنشرت فعلًا (`eg.masaad.app.debug`). **مش** حزمة التطبيق المثبت لو كان release. |
| `sha256` | بصمة الملف. **بوابة التسطيب**: لو مش مطابقة، مفيش تسطيب. |
| `signatureSha256` | بصمة شهادة توقيع الـAPK. تأكد إنها نفس شهادة النسخة المثبتة قبل التسطيب. |
| `sizeBytes`, `apkAssetName`, `apkUrl`, `tag`, `publishedAt` | بيانات النشر. |
| `minSupportedVersionCode` | أقل `versionCode` مسموح. أقل من كده = تحديث إجباري. |
| `buildRunNumber` | رقم الرن، للتتبّع بس. **مش رقم نسخة، وممنوع يتقارن بيه.** |
| `notesAr`, `notesFromCommits` | كلام الإصدار. |

### خطوات التطبيق (بالترتيب)

1. اقرا `latest.json`.
2. لو `versionCode` <= `PackageInfo.versionCode` → مفيش تحديث، خلاص.
3. نزّل `apkUrl`.
4. اتأكد إن `sha256` مطابق. مش مطابق → ارفض الملف وارجع للـReleases API.
5. اتأكد إن `apkPackageName` و`signatureSha256` بتوع الملف اللي نزّلته.
6. بس بعد كده سلّمه لـ`PackageInstaller`.

**الحزمة:** الـAPK المنشور حاليًا نسخة debug بحزمة `eg.masaad.app.debug`. تطبيق شغال بحزمة
`eg.masaad.app` (نسخة release) **مايقارنش نفسه بالمانيفست ده** — يتحقق من حزمة الـAPK وتوقيعه
بعد التنزيل بدل ما يثق في الحقل. لما يبقى فيه keystore في الأسرار، نفس الـworkflow ينشر نسخة
release ويتغير الحقل لوحده.
