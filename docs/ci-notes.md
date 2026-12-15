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
