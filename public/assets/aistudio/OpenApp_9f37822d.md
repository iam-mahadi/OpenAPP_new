# Open App (ShizuTools): পূর্ণাঙ্গ টেকনিক্যাল অডিট ও আধুনিকায়ন রোডম্যাপ  
**Open App** (com.studio.openapp / com.studio.shizutools) প্রজেক্টের **৪০টি মূল Kotlin সোর্স ফাইল** (টেস্ট ফাইল বাদে ৩৭৯.৫ KB), ম্যানিফেস্ট, Gradle কনফিগারেশন ও অ্যাসেট স্ট্রাকচার বিশ্লেষণ করে এই অ্যাকশনেবল রোডম্যাপটি তৈরি করা হয়েছে। অ্যাপটির মূল ভিত্তি (Room ক্যাশিং, LRU আইকন ক্যাশ ও Shizuku-ভিত্তিক রুটলেস ফ্রিজিং) শক্তিশালী হলেও, কিছু গুরুতর বাগ, সিকিউরিটি ফাঁক ও আর্কিটেকচারাল ঘাটতি এটিকে প্রিমিয়াম, জিরো-ল্যাগ অভিজ্ঞতা থেকে পিছিয়ে রাখছে। এই পুরো টেক্সটটি অ্যান্ড্রয়েড মোবাইলের নোট অ্যাপে (Obsidian, Markor, Samsung Notes বা Joplin) সহজে পড়ার উপযোগী **পিওর Markdown (.md)** ফরম্যাটে সাজানো হয়েছে—আপনি এটি কপি করে সরাসরি OpenApp_Audit_2026.md নামে সেভ করে ব্যবহার করতে পারবেন (টেক্সট-ভিত্তিক আউটপুট হওয়ায় আলাদা ডাউনলোডযোগ্য ফাইল অ্যাটাচমেন্ট যুক্ত করা সম্ভব নয়)।  
কাজের অগ্রাধিকার হিসেবে তিনটি বিষয় অবিলম্বে সমাধান করা দরকার। প্রথমত, ফ্লোটিং উইন্ডোর **রিসাইজ জাম্প ও ডাবল DB লোডিং ল্যাগ** দূর করা; দ্বিতীয়ত, **অ্যান্ড্রয়েড ১৬ (API 36)** সিকিউরিটি ও রিলিজ ঘাটতি (বিশেষ করে ShizukuProvider পারমিশন এবং হার্ডকোডেড debug.keystore) এবং ২০২৭ সালের ১ ফেব্রুয়ারির **16 KB মেমোরি পেজ সাইজ** ডেডলাইনের জন্য প্রস্তুতি; এবং তৃতীয়ত, TempLaunchService-এর **রিসেন্ট ক্লিয়ার রেস কন্ডিশন**, **১৮০ মিনিট টাইমআউট ক্ল্যাম্পিং** ও **সেকেন্ডে-সেকেন্ডে নোটিফিকেশন IPC স্প্যাম** বন্ধ করা। একটি গুরুত্বপূর্ণ সীমাবদ্ধতা স্পষ্ট রাখা প্রয়োজন: এই অডিটটি স্ট্যাটিক সোর্স কোড ও অফিসিয়াল ডকুমেন্টেশনের ওপর ভিত্তি করে করা হয়েছে—বাস্তব ডিভাইসে (যেমন ২–৪ GB র‍্যামের বাজেট ফোনে) কোনো Macrobenchmark বা Perfetto প্রোফাইলিং চালানো হয়নি, তাই আনুমানিক মিলিসেকেন্ড গতি বৃদ্ধির সংখ্যা অনুমান না করে আর্কিটেকচারাল ও গাণিতিক প্রভাব দেখানো হয়েছে।  
> **পলিসি প্রেক্ষাপট (ডিসেম্বর ২০২৬):** Google Play-তে ফোন ও ট্যাবলেট অ্যাপের জন্য Android 16 (API 36) টার্গেট বাধ্যতামূলক হয়েছে ৩১ আগস্ট ২০২৬ থেকে (বর্ধিত সময়সীমা ১ নভেম্বর ২০২৬ অতিক্রান্ত; Android TV-এর জন্য API 34)। পাশাপাশি ২০২৬ সালের একাধিক ডেভেলপার গাইড ও পলিসি বিশ্লেষণ অনুযায়ী ১ ফেব্রুয়ারি ২০২৭ থেকে (আর প্রায় ৫ সপ্তাহ বাকি) সব আপডেটে 16 KB মেমোরি পেজ সাইজ সাপোর্ট বাধ্যতামূলক হবে।  
>  
| অডিট ক্ষেত্র | বর্তমান অবস্থা | অগ্রাধিকার |  
|---|---|---|  
| ফ্লোটিং উইন্ডো গতি | রিসাইজ জাম্প ও ডাবল DB লোড | P0 (জরুরি) |  
| সিকিউরিটি ও রিলিজ | debug.[span_2](start_span)[span_2](end_span)keystore, R8 বন্ধ, ফাঁকা Provider | P0 (জরুরি) |  
| Auto-Freeze লজিক | রেস কন্ডিশন ও ১৮০ মি. ক্ল্যাম্পিং | P0 (জরুরি) |  
| টেক স্ট্যাক ও Compose | BOM 2024.09.00 (পুরোনো) | P1 (উচ্চ) |  
| UI/UX ও ছোট ফোন | ওল্ড পপআপ মেনু, টেক্সট র‍্যাপিং | P1 (উচ্চ) |  
| রিপো ও অ্যাসেট ব্লট | ২.৪২ MB aistudio + ৫২৩.৫ KB আইকন | P2 (পলিশ) |  
## ১. পারফরম্যান্স অপ্টিমাইজেশান ও লেটেন্সি রিডাকশন  
### কোল্ড ও ওয়ার্ম স্টার্ট-আপ অপ্টিমাইজেশান  
প্রজেক্টের app/build.gradle.kts ফাইলে release বিল্ডে isMinifyEnabled = false সেট করা আছে এবং isShrinkResources অনুপস্থিত। এর ফলে material-icons-extended-এর অব্যবহৃত হাজার হাজার ভেক্টর আইকনসহ পুরো Compose রানটাইম কোনো শ্রিংকিং ছাড়াই APK-তে ঢুকে পড়ে, যা DEX ফাইল বড় করে ও কোল্ড স্টার্ট ধীর করে। প্রজেক্টটিতে androidx.profileinstaller:profileinstaller:1.4.1 এবং androidx.core:core-splashscreen:1.2.0-ও যুক্ত নেই। Android অফিসিয়াল ডকুমেন্টেশনের সাধারণ তথ্য অনুযায়ী **Baseline Profiles** যুক্ত করলে মেথড কভারেজ প্রায় ৩০% বাড়ে ও অ্যাপ পারফরম্যান্স প্রায় ১৫% উন্নত হয়, আর **Startup Profiles** কোল্ড স্টার্টে আরও প্রায় ১৫% অতিরিক্ত গতি দিতে পারে। তবে এটি Open App-এর নিজস্ব বেঞ্চমার্ক নয়, এবং একটি বাস্তব সীমাবদ্ধতা রয়েছে: Google Play-এর বাইরে GitHub থেকে সরাসরি APK সাইডলোড করলে ইনস্টলের সময় Play Cloud Profile পাওয়া যায় না; তখন profileinstaller ও ব্যাকগ্রাউন্ড dexopt সম্পন্ন না হওয়া পর্যন্ত পূর্ণ সুবিধা মেলে না।  
কোডবেসের স্টার্ট-আপ পাথে আরও তিনটি অপ্রয়োজনীয় কাজ চিহ্নিত হয়েছে। প্রথমত, ShizukuManager.init() দুবার কল হয়—একবার OpenAppApplication.onCreate()-এ এবং আরেকবার MainActivity.onCreate()-এ; এটি শুধু Application ক্লাসে একবার হওয়া উচিত। দ্বিতীয়ত, MainContainer.kt-এ beyondViewportPageCount = 1 থাকায় HomeViewModel এবং AppsViewModel উভয়ের init ব্লক অ্যাপ খোলার সাথে সাথেই আলাদাভাবে initAndPreloadAppsCache() ও cachedAppsFlow কালেকশন শুরু করে ডাবল কাজ তৈরি করে। তৃতীয়ত, AppManagerRepository.syncInstalledAppsChunked() মেথডে pm.getInstalledPackages(PackageManager.GET_META_DATA) কল করে সব ইনস্টলড অ্যাপের আইকন LruCache-এ প্রিলোড করা হচ্ছে। অপ্রয়োজনীয় META_DATA বান্ডেল IPC ওভারহেড বাড়ায় এবং কখনো না দেখা অ্যাপের বিটম্যাপ বানিয়ে স্টার্ট-আপ CPU ও মেমোরি নষ্ট করে।  
### মেমোরি লিক, রিকম্পোজিশন স্টর্ম ও ব্যাকগ্রাউন্ড অপচয়  
সোর্স কোড বিশ্লেষণে বেশ কয়েকটি মেমোরি লিক ও প্রতি সেকেন্ডে অপ্রয়োজনীয় IPC/অ্যালোকেশন অপচয় ধরা পড়েছে। নিচের টেবিলে প্রতিটি সমস্যার মূল কারণ ও একটি ধারণাগত ওয়ার্কলোডে (যেমন ৩টি সক্রিয় অ্যাপ ৩০ মিনিট বা ১৫০টি ইনস্টলড + ১২টি পিনড অ্যাপ) এর প্রভাব দেখানো হলো।  
| সমস্যা ও অবস্থান | মূল কারণ / প্রভাব |  
|---|---|  
| Service স্কোপ লিক (TempLaunchService, PinnedFolderOverlayService) | CoroutineScope(Dispatchers.Main + Job()) onDestroy()-এ cancel() করা হয় না। |  
| Activity স্কোপ লিক (PinnedFolderActivity, ShortcutLauncherActivity) | আনম্যানেজড CoroutineScope(Dispatchers.IO) সরাসরি Activity ধরে রাখে। |  
| নোটিফিকেশন IPC স্প্যাম (TempLaunchService.kt) | প্রতি ১ সেকেন্ডে notify(); ধারণাগত ৩ অ্যাপ × ৩০ মি.-এ **৫,৪০০ কল** (Chronometer-এ **৬ কল**, ৯৯.৮৯% কম)। |  
| রিসেন্ট শেল ফর্কিং (TempLaunchService.kt) | সেশন চলাকালীন প্রতি ২.৫ সেকেন্ডে dumpsys; ৩০ মি.-এ **৭২০টি** ও ১ ঘণ্টায় **১,৪৪০টি** ফর্ক। |  
| AppInfo অ্যালোকেশন (AppManagerRepository.kt) | প্রতি ১ সে. টাইমার টিক-এ combine চলে; ১৫০+১২ অ্যাপে **১৬২ অবজেক্ট/সে. (৯,৭২০/মি.)**। |  
| @Immutable অকার্যকর (AppManagerRepository.kt) | AppInfo-তে মিউটেবল Drawable? আছে এবং globalCachedAppList কখনো ক্লিয়ার হয় না। |  
| পাইপ ডেডলক ঝুঁকি (ShizukuManager.kt) | stdout ও stderr ক্রমানুসারে পড়া হয়; বড় আউটপুটে প্রসেস আটকে যেতে পারে। |  
| Slider ডিস্ক রাইট (FloatingThemeSettingsCard.kt) | স্লাইডারের প্রতিটি onValueChange ফ্রেমে সরাসরি DataStore ডিস্ক রাইট হয়। |  
মেমোরি বাজেটের দিকে তাকালে দেখা যায়, AppIconCache.kt-এ ক্যাশ সীমা maxMemory / 8 রাখা হয়েছে, যা একটি ২৫৬ MB heap-এর ৪ GB ফোনে প্রায় **৩২ MB** হতে পারে। একটি ধারণাগত হিসাবে (ARGB_8888 ফরম্যাটে) ১৫০টি অ্যাপ ক্যাশ করলে বর্তমান ডিফল্ট 96 px-এ **৫.২৭ MB** এবং 144 px-এ **১১.৮৭ MB** লাগে; কিন্তু কখনো ShortcutHelper-এর মতো 256 px-এ বাড়ালে তা **৩৭.৫০ MB** হয়ে ৩২ MB সীমা ছাড়িয়ে যাবে। বিপরীতে শুধু ১২টি পিনড অ্যাপ রাখলে 96 px-এ মাত্র **৪৩২ KB** ও 144 px-এ **৯৭২ KB** RAM লাগে। এছাড়া AppIconCache.kt-এ কোনো onTrimMemory() নেই, lruCache.get(pkg) == null শর্ত থাকায় অ্যাপ আপডেট হলেও আইকন রিফ্রেশ হয় না, এবং এরর ব্লকে খালি নতুন Bitmap রিটার্ন করে RAM অপচয় হয়। Android অফিসিয়াল রেফারেন্স অনুযায়ী Android 14–17 (API 34–37) ভার্সনে OS শুধুমাত্র TRIM_MEMORY_UI_HIDDEN (20) ও TRIM_MEMORY_BACKGROUND (40) পাঠায়—তাই >= তুলনা দিয়ে ক্যাশ ট্রিম করা জরুরি।  
রিকম্পোজিশন ও স্টেট সিঙ্কে আরও তিনটি নির্দিষ্ট বাগ রয়েছে। প্রথমত, **HomeViewModel.kt-এ ফ্রিজড অর্ডার বাগ:** একবার ড্র্যাগ-অ্যান্ড-ড্রপ করলেই _customPinnedAppsOrder স্থায়ীভাবে নন-নাল হয়ে dbPinnedList-কে ঢেকে দেয়, ফলে পরে অ্যাপ পিন/আনপিন বা ফ্রিজ করলেও ড্যাশবোর্ডে আপডেট আসে না। দ্বিতীয়ত, **HomeScreen.kt-এ স্টেল ক্লোজার:** pointerInput(appInfo.packageName) ব্লকের ভেতর rememberUpdatedState ছাড়াই uiState.pinnedApps ধরা হয়েছে, যা দ্রুত ড্র্যাগে ইনডেক্স ভুল করতে পারে। তৃতীয়ত, **SettingsScreen.kt**-এ হিস্ট্রি LazyColumn আইটেমে key অনুপস্থিত। পাশাপাশি ShortcutLauncherActivity.kt-এ appIconDrawable লোড করেও কোথাও ব্যবহার করা হয় না।  
### ফ্লোটিং উইন্ডো জিরো-লোড ও নো-জাম্প আর্কিটেকচার  
ফ্লোটিং উইন্ডো ওপেন করার সময় ছোট আকারে খুলে লোডিং নিয়ে পরে বড় হওয়ার যে সমস্যাটি হচ্ছে, তার পেছনে কোডবেসে পাঁচটি সুনির্দিষ্ট কারণ রয়েছে। প্রথমত, FloatingWindowFastPrefs.saveHeightFraction() মেথডটি পুরো কোডবেসের কোথাও কল করা হয়নি, ফলে PinnedFolderActivity সবসময় হার্ডকোডেড 0.58f উচ্চতা ও 0.92f প্রস্থে (সর্বোচ্চ ৪৪০ dp) উইন্ডো খোলে। দ্বিতীয়ত, LightFloatingFolderView.kt DataStore থেকে থিম আসার অপেক্ষায় প্রথম ফ্রেমে হার্ডকোডেড PRESET_FROSTED_GLASS (340dp × 390dp) দেখায়, আর ৫০–১৫০ মিলিসেকেন্ড পরে DataStore ডেটা এলেই কার্ডের রঙ ও সাইজ হঠাৎ লাফিয়ে বদলে যায়। তৃতীয়ত, PinnedSnapshotCache-এ ডেটা থাকলেও LaunchedEffect(Unit) আবার SQLite থেকে getAllApps().first() দিয়ে সব অ্যাপ পড়ে। চতুর্থত, আইকন গ্রিডে LazyVerticalGrid-এর বদলে Column(verticalScroll) ও chunked() ব্যবহার করা হয়েছে এবং প্রতি রিকম্পোজিশনে remember ছাড়াই AppIconCache.get() ও .asImageBitmap() চলে। পঞ্চমত, Theme.FloatingDialog-এ Animation.Di[span_4](start_span)[span_4](end_span)alog অ্যানিমেশন সেট করা আছে।  
এই ল্যাগ ও রিসাইজ জাম্প দূর করতে একটি চার-স্তরের আর্কিটেকচারাল পরিবর্তন দরকার। প্রথমত, **FloatingFastConfig (ফ্রেম-০ সিঙ্ক্রোনাস স্ন্যাপশট):** থিম, প্রস্থ, উচ্চতা, কলাম বা হেডার বদলালেই DataStore-এর পাশাপাশি একটি @Volatile RAM সিঙ্গেলটন ও SharedPreferences-এ মান সেভ হবে, যা OpenAppApplication.onCreate()-এ প্রি-ওয়ার্ম থাকবে—ফলে প্রথম ফ্রেমেই ১০০% সঠিক সাইজ ও থিম রেন্ডার হবে। দ্বিতীয়ত, **হালকা ট্র্যাম্পোলিন PinnedFolderActivity:** Android লঞ্চারের ShortcutInfoCompat সরাসরি Service Intent চালু করতে পারে না বলে Activity এন্ট্রি-পয়েন্ট রাখা প্রয়োজন, তবে ওভারলে পারমিশন থাকলে Theme.NoDisplay ব্যবহার করে onCreate()-এ তাৎক্ষণিক PinnedFolderOverlayService.startOverlay(this) ও finish() কল করে ফ্ল্যাশ ও ডায়ালগ অ্যানিমেশন বন্ধ করতে হবে (Theme.NoDisplay-তে onCreate()-এ অবশ্যই finish() কল করা বাধ্যতামূলক)। তৃতীয়ত, **স্মার্ট ওয়ার্ম ওভারলে পুল:** প্রতিবার dismiss-এ ComposeView ও OverlayLifecycleOwner সম্পূর্ণ ধ্বংস না করে removeView করার পর মেমোরিতে হালকা প্রি-ওয়ার্মড হোল্ডার রাখা যেতে পারে (এবং TRIM_MEMORY_BACKGROUND এলে ছেড়ে দেওয়া হবে); তবে সবসময় স্ক্রিনে দৃশ্যমান ট্রান্সপারেন্ট ওভারলে রাখবেন না। চতুর্থত, **LazyVerticalGrid ও লো-RAM সেফ ব্লার:** আইকন গ্রিডকে LazyVerticalGrid-এ রূপান্তর করুন এবং Android 12+ (API 31+) ও isCrossWindowBlurEnabled == true এবং !isLowRamDevice শর্তে FLAG_BLUR_BEHIND / blurBehindRadius দিন, যাতে লো-RAM ফোনে ফ্রেম ড্রপ না ঘটে।  
| ফ্লোটিং উইন্ডো অংশ | বর্তমান অবস্থা | অপ্টিমাইজড ডিজাইন |  
|---|---|---|  
| ওপেনিং সাইজ ও থিম | 340×390 থেকে হঠাৎ জাম্প | ফ্রেম-০ তেই সঠিক টার্গেট সাইজ লক |  
| আইকন গ্রিড ও ক্যাশ | Column + chunked, ডাবল DB কুয়েরি | LazyVerticalGrid + remember(pkg) |  
| আইকন ক্যাশ ট্রিমিং | সব অ্যাপ প্রিলোড, ট্রিম নেই | পিনড-ফার্স্ট + onTrimMemory |  
| ব্যাকড্রপ ব্লার | ব্লার নেই, শুধু ডিম স্ক্রিম | API 31+ ও নন-লো-RAM এ ব্লার |  
## ২. অ্যান্ড্রয়েড ১৬ কমপ্লিটিবিলিটি ও মডার্ন টেক স্ট্যাক  
### অ্যান্ড্রয়েড ১৬ (API 36) কমপ্লায়েন্স ও সিকিউরিটি চেকলিস্ট  
প্রজেক্টটিতে ইতিমধ্যেই compileSdk = 36 ও targetSdk = 36 কনফিগার করা আছে, যা Google Play-এর ৩১ আগস্ট ২০২৬ টার্গেট রুল পূরণ করে। তবে API 36 টার্গেট করলে Android 16 ডিভাইসে বেশ কিছু আচরণগত পরিবর্তন বাধ্যতামূলকভাবে সক্রিয় হয় এবং কোডবেসে কয়েকটি সিকিউরিটি ও ইনসেট ঝুঁকি পাওয়া গেছে।  
**Edge-to-Edge ও ইনসেট বাগ:** API 36 টার্গেট করলে Android 16-এ windowOptOutEdgeToEdgeEnforcement অকার্যকর হয়ে যায়। ভালো দিক হলো ম্যানিফেস্টে অপ্ট-আউট নেই। তবে themes.xml-এ থাকা ডেপ্রিকেটেড statusBarColor ও navigationBarColor Android 16-এ কাজ করে না এবং ডেভেলপার মাইগ্রেশন প্রতিবেদন অনুযায়ী তিন-বাটন নেভিগেশনে সিস্টেম স্বয়ংক্রিয়ভাবে প্রায় ৮০% ওপেক ব্যাকগ্রাউন্ড বসিয়ে দেয়। ইনসেট হ্যান্ডলিংয়ে একটি সূক্ষ্ম লেআউট অসামঞ্জস্য পাওয়া গেছে: MainContainer.kt bottomBar দেখানোর সময় innerPadding.calculateBottomPadding() দিয়ে HorizontalPager-কে নেভিগেশন বারের ওপরেই রাখে, তাই AppsScreen.kt নেভিগেশন বারের নিচে কাটা পড়ে না—বরং HomeScreen.kt-এর অতিরিক্ত 90.dp প্যাডিং বাড়তি ফাঁকা জায়গা তৈরি করে। প্রকৃত ঝুঁকি **SettingsScreen.kt-এ:** সেটিংস খোলা থাকলে MainContainer-এ bottomBar হাইড হয় এবং contentWindowInsets = WindowInsets(0, 0, 0, 0) থাকায় innerPadding.calculateBottomPadding() শূন্য হয়ে যায়—ফলে সেটিংস স্ক্রিন শুধু হার্ডকোডেড bottom = 80.dp-এর ওপর নির্ভর করে (navigationBarsPadding() ছাড়া)।  
**Predictive Back ও বড় স্ক্রিন (sw600dp+):** Android 16-এ android:enableOnBackInvokedCallback ডিফল্ট true থাকে এবং onBackPressed() ও KEYCODE_BACK আর কল হয় না। SettingsScreen.kt-এ BackHandler ব্যবহার করা ঠিক আছে (এটি OnBackPressedDispatcher-এর মাধ্যমে কাজ করে), কিন্তু MainContainer.kt if (isSettingsOpen) দিয়ে স্ক্রিন বদলানোয় ব্যাক সোয়াইপের কোনো প্রিভিউ অ্যানিমেশন দেখা যায় না। navigation-compose বা PredictiveBackHandler যুক্ত করলে প্রিমিয়াম সোয়াইপ-ব্যাক অভিজ্ঞতা পাওয়া যাবে। এছাড়া Android 16-এ sw600dp+ ট্যাবলেট ও ফোল্ডেবলে ওরিয়েন্টেশন ও রিসাইজ রেস্ট্রিকশন উপেক্ষা করা হয় (API 37 থেকে অপ্ট-আউটও থাকবে না)। ম্যানিফেস্টে ওরিয়েন্টেশন লক না থাকা ইতিবাচক, কিন্তু বড় স্ক্রিনের জন্য NavigationRail বা ListDetailPaneScaffold যুক্ত করা এখনো বাকি।  
**16 KB পেজ সাইজ ও ম্যানিফেস্ট সিকিউরিটি:** app/build.gradle.kts-এ jniLibs { useLegacyPackaging = false } থাকায় আনকমপ্রেসড .so প্যাকেজিং প্রস্তুত আছে, তবে ১ ফেব্রুয়ারি ২০২৭ ডেডলাইনের আগে রিলিজ APK/AAB-এর সব ট্রানজিটিভ নেটিভ লাইব্রেরি APK Analyzer দিয়ে ১৬ KB অ্যালাইনমেন্ট যাচাই করতে হবে। সবচেয়ে বড় সিকিউরিটি গ্যাপটি **AndroidManifest.xml-এ ShizukuProvider**-এ: এটি exported="true" হলেও **android:permission="android.permission.INTERACT_ACROSS_USERS_FULL"** অনুপস্থিত। অফিসিয়াল ShizukuProvider ডকুমেন্টেশন অনুযায়ী এই পারমিশন ছাড়া অন্য সাধারণ অ্যাপ প্রোভাইডারটি অ্যাক্সেস করতে পারে। পাশাপাশি MainActivity ও ShortcutLauncherActivity উভয়ই com.studio.shizutools.ACTION_TEMP_LAUNCH এক্সপোর্ট করে রেখেছে; Safer Intents-এর জন্য <application> ট্যাগে android:intentMatchingFlags="enforceIntentFilter" যোগ করা এবং অপ্রয়োজনীয় WAKE_LOCK ও RECEIVE_BOOT_COMPLETE[span_22](start_span)[span_22](end_span)[span_25](start_span)[span_25](end_span)D পারমিশন মুছে ফেলা উচিত।  
**Android 16 Live Updates (Progress-Centric Notifications):** Android 16-এ POST_PROMOTED_NOTIFICATIONS পারমিশন ও NotificationCompat.Builder.setRequestPromotedOngoing(true) ব্যবহার করে প্রমোটেড অনগোয়িং নোটিফিকেশন দেখানো সম্ভব। শর্তাবলি: Standard Style/ProgressStyle হতে হবে, FLAG_ONGOING_EVENT ও contentTitle থাকতে হবে, RemoteViews বা গ্রুপ সামারি বা setColorized(true) হওয়া যাবে না, চ্যানেল IMPORTANCE_MIN হওয়া যাবে না এবং NotificationManagerCompat.canPostPromotedNotifications() (androidx.core 1.17.0+) যাচাই করতে হবে (ইউজারের জন্য Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS ফলব্যাক ActivityNotFoundException ক্যাচসহ)। তবে Google-এর অফিসিয়াল ব্যবহার-নীতিমালা এটি মূলত নেভিগেশন, কল, রাইডশেয়ার বা ডেলিভারির মতো চলমান সময়-সংবেদনশীল কাজের জন্য নির্ধারণ করেছে—অ্যাপ ফিচারের দ্রুত অ্যাক্সেসের জন্য নয়। তাই এটি বাধ্যতামূলক না রেখে অপশনাল ফিচার হিসেবে বিবেচনা করা ও পরীক্ষা করে ব্যবহার করাই নিরাপদ।  
### ২০২৬ সালের আধুনিক টেক স্ট্যাক তুলনা (দুই-ট্র্যাক কৌশল)  
বর্তমান libs.versions.toml ফাইলটি compose-bom:2024.09.00-এ আটকে আছে। ডিসেম্বর ২০২৬-এর স্থিতিশীল রিলিজ অনুযায়ী দুটি বাস্তবসম্মত আপগ্রেড পথ রয়েছে—কারণ সর্বশেষ Compose BOM 2026.11.01 (Compose 1.13 + Material 3 1.5.0 Expressive) ব্যবহার করতে **compileSdk 37.1** ও **Kotlin 2.2+** প্রয়োজন হয় (আর compose-bom:2026.08.00+ এর ক্ষেত্রেই SDK 37 লাগে):  
| লাইব্রেরি | বর্তমান | ট্র্যাক A (SDK 36) / ট্র্যাক B (SDK 37.1) |  
|---|---|---|  
| Compose BOM | 2024.09.00 | 2026.06.01 / 2026.11.01 |  
| Material 3 | পুরোনো BOM | BOM-ম্যানেজড M3 / **M3 1.5.0 Expressive** |  
| Activity Compose | 1.10.1 | 1.13.0 (স্থিতিশীল) |  
| Room Database | 2.7.0 | 2.8.5 (স্থিতিশীল) |  
| DataStore Prefs | 1.1.7 | 1.3.0 (স্থিতিশীল) |  
| Core KTX | 1.18.0 | 1.18.0 (আপ-টু-ডেট) |  
| ProfileInstaller | নেই | 1.4.1 (স্থিতিশীল) |  
| SplashScreen | নেই | 1.2.0 (স্থিতিশীল) |  
| Navigation | 2.8.9 অব্যবহৃত | 2.10.2 (সক্রিয় ব্যবহার) |  
| AGP / Gradle | 9.1.1 / 9.3.1 | 9.2.1 / 9.4.1–9.6.1 |  
| Kotlin / KSP | 2.2.10 / 2.3.5 | 2.3.21 / 2.3.6–2.3.9 |  
একটি কারিগরি সতর্কতা মাথায় রাখা দরকার: androidx.lifecycle রিলিজ নোটে Compose compileSdk আপডেটের জন্য ন্যূনতম AGP 9.2.0[span_31](start_span)[span_31](end_span)[span_33](start_span)[span_33](end_span) উল্লেখ করা হয়েছে, আবার কিছু GitHub ইস্যুতে AGP 9.x বিল্ট-ইন Kotlin ও KGP 2.3.x ম্যাট্রিক্স নিয়ে অসামঞ্জস্যের কথা উঠে এসেছে (যদিও ২০২৬ সালের অন্য প্রজেক্টগুলো AGP 9.1.1/9.2.1 ও Kotlin 2.3.21 একসাথে চালাচ্ছে)। app/build.gradle.kts-এ আলাদাভাবে org.jetbrains.kotlin.android প্লাগইন না থাকায় প্রজেক্টটি AGP 9 বিল্ট-ইন Kotlin-এর জন্য আগেই প্রস্তুত। তবুও BOM 2026.11.01 ও compileSdk 37.1-এ যাওয়ার আগে (যেখানে targetSdk = 36 রাখা যাবে) আলাদা ব্রাঞ্চে Gradle সিন্ক ও টেস্ট যাচাই করুন; পাশাপাশি Compose 1.13-এ ভ্যালু-ভিত্তিক BasicTextField ও VisualTransformation ডেপ্রিকেটেড হওয়ায় ভবিষ্যতে TextFieldState ব্যবহার করতে হবে।  
### আর্কিটেকচার, ক্লিন কোড ও রিপোজিটরি ব্লট অডিট  
অ্যাপটি MVVM কাঠামো ব্যবহার করলেও রক্ষণাবেক্ষণের দিক থেকে বেশ কিছু বড় ঘাটতি রয়েছে। মোট ৩৭৯.৫ KB (৩৮৮,৬২০ বাইট) মূল Kotlin কোডের মধ্যে মাত্র তিনটি UI ফাইল—SettingsScreen.kt (৪৭.৯ KB), FloatingThemeSettingsCard.kt (৪৩.৪ KB) ও LightFloatingFolderView.kt (৩২.৮ KB)—একাই **৩২.৭%** (১২৪.১ KB) জায়গা দখল করে আছে; HomeScreen.kt (২৯.৭ KB) যোগ করলে তা দাঁড়ায় **৪০.৫%** (১৫৩.৮ KB)। এগুলো ছোট কম্পোনেন্ট ও স্টেট-হোল্ডারে ভাগ করা জরুরি। MainActivity.kt-এ ম্যানুয়ালি AppDatabase, Repository ও ৩টি ViewModelProvider.Factory বানানোর বদলে একটি হালকা AppContainer সিঙ্গেলটন (অথবা Hilt/Koin) ব্যবহার করলে কোড পরিষ্কার থাকবে। ViewModel-গুলোতে ছড়িয়ে থাকা MutableStateFlow-গুলোর বদলে sealed interface UiEvent ও একবার দেখানোর Snackbar/Toast ইভেন্টের জন্য Channel<UiEffect> ব্যবহার করুন। এছাড়া SettingsScreen.kt-এ পুরোনো androidx.compose.ui.platform.LocalLifecycleOwner-এর বদলে androidx.lifecycle.compose.LocalLifecycleOwner এবং RTL সমর্থনের জন্য Icons.AutoMirrored.Filled.ArrowBack ব্যবহার করা উচিত।  
ব্যাকএন্ড ও রিলিজ পাইপলাইনে আরও চারটি গুরুত্বপূর্ণ সমস্যা ধরা পড়েছে। প্রথমত, রিপোতে OpenAppShellService.kt ও IOpenAppShellService.aidl পড়ে থাকলেও সেগুলো অব্যবহৃত, আর ShizukuManager.kt রিফ্লেকশন দিয়ে Shizuku.newProcess চালাচ্ছে—অথচ অফিসিয়াল Shizuku-API ডকুমেন্টেশন স্পষ্ট বলছে **UserService সব ক্ষেত্রে newProcess-কে প্রতিস্থাপন করতে পারে, কারণ newProcess টেক্সট-ভিত্তিক হওয়ায় ধীর ও অনির্ভরযোগ্য**। এমনকি OpenAppShellService.kt-এ exitProcess ইম্পোর্ট থাকলেও destroy()-তে কল করা হয়নি। দ্বিতীয়ত, পুরোনো APP_OVERVIEW.md ডক্সে awaitBinderAndPermission() ও ৮ বার রিট্রাই launchPackage()-এর কথা থাকলেও বর্তমান ShizukuManager.kt-এ সেগুলো নেই, এবং AppManagerRepository.freezeApp()-এর `if (res.success |  
| !ShizukuManager.isServiceRunning.value)শর্তটি Shizuku বন্ধ থাকলেও মিথ্যা"Frozen successfully"দেখিয়ে DB আপডেট করে দেয়। তৃতীয়ত,app/build.gradle.kts-এ releaseবিল্ডেdebug.keystore ("android") হার্ডকোডেড, আর proguard-rules.pro-এ পুরো data.**প্যাকেজ ও অব্যবহৃতcoil.**রাখা হয়েছে। চতুর্থত, রিপোজিটরিতে প্রচুর ব্লট জমে আছে:public/assets/aistudio/ফোল্ডারে ১০টি ফাইল মিলে **২.৪২ MB** (মোট ৩.৫৮ MB রিপোর **৬৭.৫%**),res/-এ একই **৪১,২৩৬ বাইটের** লঞ্চার আইকন ১৪ বার কপি হয়ে **৫২৩.৫ KB** অপচয় করেছে (মোট প্রায় ২.৯৩ MB ব্লট), ৪টি অব্যবহৃত Kotlin ফাইল (OpenAppShellService.kt, DeviceOverviewSection.kt, StatsWidgetCard.kt, DrawablePainterHelper.kt= ১৩.২ KB / ৩.৫%),libs.versions.toml-এ **৩৪টি** অব্যবহৃত এন্ট্রি, build.gradle.kts-এ অব্যবহৃত work-runtime-ktx, এবং রুট Gradle-এ **৩টি** অব্যবহৃত প্লাগইন (roborazzi, secrets, google-services`) পড়ে আছে।  
## ৩. ইউআই/ইউএক্স ও প্রিমিয়াম Material 3 ডিজাইন ওভারহোল  
### Material 3 Expressive ও ডাইনামিক কালার  
ফ্লোটিং উইন্ডোতে ওয়ালপেপার-ভিত্তিক ডাইনামিক কালার থাকলেও মূল অ্যাপের Theme.kt-এ dynamicColor: Boolean = false হার্ডকোড করা আছে। Android 12+ ডিভাইসে এটি ডিফল্টভাবে true (ইউজার-টগলেবল) করলে পুরো অ্যাপ ওয়ালপেপারের সাথে মিলে আধুনিক "Material You" লুক পাবে। ট্র্যাক B (Material 3 1.5.0) ব্যবহার করলে MaterialExpressiveTheme ও MotionScheme.expressive() চালু করে প্রিমিয়াম স্প্রিং মোশনও পাওয়া যাবে।  
ফ্ল্যাট কালো বা একরঙা সাদা ব্যাকগ্রাউন্ডের বদলে **টোনাল সারফেস হায়ারার্কি** ব্যবহার করলে ইন্টারফেস অনেক বেশি পরিশীলিত দেখায়। স্ক্রিনের মূল ব্যাকগ্রাউন্ডে surfaceContainerLowest, কার্ডগুলোতে (PinnedAppCard ও Settings কার্ড) surfaceContainerLow + সূক্ষ্ম 0.5.dp–1.dp outlineVariant বর্ডার, আর মেনু/বটম শিট/ফ্লোটিং হেডারে surfaceContainerHigh ব্যবহার করুন। বর্তমান Color.kt-এর FrozenBadgeBg (#F2B8B5) ও ActiveBadgeBg (#C2E7FF) হালকা পেস্টেল হওয়ায় ডার্ক মোডে PinnedAppCard-এর স্ট্যাটাস ডট ও ব্যাজ ফ্যাকাশে দেখায়। ডার্ক মোডের জন্য উচ্চ-কনট্রাস্ট টোনাল কালার ব্যবহার করুন—যেমন Frozen টেক্সট #FFB4AB / ব্যাকগ্রাউন্ড #93000A (৩০% আলফা) এবং Active টেক্সট #86EFAC / ব্যাকগ্রাউন্ড #14532D (৪৫% আলফা)।  
### ডার্ক মোড, মোশন ও মাইক্রো-ইন্টারঅ্যাকশন  
বর্তমান DarkBackground (#141218)-এর পাশাপাশি একটি **Pure AMOLED (#000000)** টগল যুক্ত করলে OLED স্ক্রিনে প্রিমিয়াম কনট্রাস্ট ও ব্যাটারি সাশ্রয় মিলবে। সব অ্যানিমেশন হালকা GPU-অ্যাক্সিলারেটেড graphicsLayer-এ সীমাবদ্ধ রাখুন যাতে লো-এন্ড ফোনেও ফ্রেম ড্রপ না হয়। ফ্লোটিং উইন্ডোর এন্ট্রি ও এক্সিটে হঠাৎ পপ করার বদলে scaleIn(initialScale = 0.92f) + fadeIn(tween(180)) দিন; ফ্রিজ সুইচ ও পিন বাটনে animateColorAsState ও হালকা হ্যাপটিক ফিডব্যাক (Confirm / TextHandleMove) যোগ করুন; আর ড্যাশবোর্ড ↔ সেটিংস পরিবর্তনে PredictiveBackHandler বা Navigation Compose-এর শেয়ার্ড-অ্যাক্সিস স্লাইড-ফেড যুক্ত করুন। শর্টকাট লঞ্চে লম্বা "Opening AppName..." টেক্সটের বদলে ক্যাশ ও Shizuku রেডি থাকলে সরাসরি অ্যাপ ওপেন করুন, অথবা ট্র্যাক B-এ Material 3 1.5.0-এর Expressive LoadingIndicator (ট্র্যাক A-এ মিনিমাল CircularProgressIndicator) দেখান।  
### ছোট ফোনের জন্য মিনিমালিস্ট ও ইউজার-ফ্রেন্ডলি লেআউট  
ছোট স্ক্রিনে (৩৬০ dp প্রস্থ) ও এক হাতে ব্যবহারের স্বাচ্ছন্দ্য বাড়াতে চারটি সুনির্দিষ্ট লেআউট সংস্কার কার্যকর হবে। প্রথমত, **আধুনিক থ্রি-ডট (⋮) মেনু:** PinnedAppCard-এর সাধারণ পপআপ DropdownMenu বদলে RoundedCornerShape(24.dp) ও surfaceContainerHigh সারফেসের **ModalBottomSheet** দিন, যেখানে অ্যাপ আইকনসহ 48.dp+ টাচ-টার্গেটে Create Shortcut, Freeze/Unfreeze Now, Copy Package ও Unpin থাকবে। দ্বিতীয়ত, **ড্যাশবোর্ড কুইক বার:** Pinned Apps হেডারের নিচে এক লাইনের কম্প্যাক্ট স্ট্যাটস পিল (পিনড, অ্যাক্টিভ ও ফ্রোজেন সংখ্যা) এবং এক-ট্যাপ Freeze All[span_46](start_span)[span_46](end_span) Active চিপ রাখুন; আর PinnedAppCard-এ ইতিমধ্যেই প্যাকেজ নেম লুকানো থাকায় (শুধু লং-প্রেস কপিতে আছে) সেটিকে বজায় রেখে ActiveTempSessionsCard ও ActiveTempLaunchCard-এর লম্বা প্যাকেজ নেম সরিয়ে শুধু অ্যাপ নাম ও মোনোস্পেস টাইমার রাখুন। তৃতীয়ত, **সেটিংস বাটন র‍্যাপিং ও টেক্সট বাগ ফিক্স:** Copy JSON, Share, Backup Now ও Restore বাটনে maxLines = 1, softWrap = false ও FlowRow/সমান প্রস্থ দিন যাতে ছোট স্ক্রিনে অক্ষর ভেঙে না যায়; SettingsScreen.kt-এর prof.take(4) বাগ (যেটি "BALA", "AGGR", "BATT" দেখায়) বদলে "Balanced", "Aggressive", "Saver" করুন; এবং হার্ডকোডেড "Open App v3.2.0-STABLE" টেক্সটের বদলে BuildConfig.VERSION_NAME দেখান। চতুর্থত, **অ্যাপ ম্যানেজার সেফটি ফিল্টার:** AppsScreen.kt-এ ভুলবশত সিস্টেম অ্যাপ ফ্রিজ হওয়া ঠেকাতে ডিফল্ট **"User Apps Only"** টগল এবং কার্ডে হালকা SwipeToDismissBox (Swipe-to-Freeze / Pin) জেসচার যুক্ত করুন।  
## ৪. নতুন ফিচার, ক্রিটিক্যাল বাগ ফিক্স ও লজিক আপগ্রেড  
### ক্রিটিক্যাল রিগ্রেশন সমাধান: Auto-Freeze ও Timeout সিঙ্ক  
আপনার টেস্ট রিপোর্টে উল্লিখিত **হোমস্ক্রিনে গেলে অ্যাপ ডিজেবল হওয়া বনাম রিসেন্ট Clear All-এ ফ্রিজ না হওয়া** সমস্যাটির পেছনে TempLaunchService.kt-এ তিনটি প্রকৃত কোডগত কারণ রয়েছে। প্রথমত, **রেস কন্ডিশন:** launchCountdownJob() Dispatchers.Main-এ প্রতি সেকেন্ডে existing.copy(remainingSeconds = currentSecs) করে activeSe[span_48](start_span)[span_48](end_span)ssions ম্যাপে নতুন অবজেক্ট বসায়, অথচ startRecentsMonitor() Dispatchers.IO-তে পুরোনো অবজেক্টের seenInRecents ও missingStreak পরিবর্তন করে—ফলে স্টেট ফ্ল্যাগ হারিয়ে যায় বা অপ্রত্যাশিত আচরণ করে। দ্বিতীয়ত, **অসঙ্গত setDeleteInte[span_49](start_span)[span_49](end_span)nt ও অতিরিক্ত চওড়া Regex:** নোটিফিকেশনে setDeleteIntent থাকায় ভুলবশত নোটিফিকেশন সোয়াইপ করলেই অ্যাপ সাথে সাথে ফ্রিজ হয়ে যায়, আর RECENT_PKG_REGEX পুরো dumpsys activity recents ডাম্পের হিস্ট্রি লাইনও ধরে ফেলে। তৃতীয়ত, **onTaskRemoved() সীমাবদ্ধতা:** এটি কেবল **Open App-এর নিজস্ব টাস্ক** রিসেন্ট থেকে মুছলে কাজ করে—অথচ PinnedFolderActivity-তে excludeFromRecents="true" থাকায় Open App-এর টাস্ক প্রায়ই রিসেন্টে থাকেই না এবং Realme/ColorOS-এর মতো OEM স্কিনে Clear All আচরণ অনির্দিষ্ট হয়। সমাধান হিসেবে seenInRecents ও missingStreak-কে আলাদা ConcurrentHashMap<String, RecentsState>-এ সরান, শুধুমাত্র dumpsys activity recents-এর সক্রিয় Task{ ব্লকগুলো পার্স করে ২ বার অনুপস্থিতি নিশ্চিত করুন, setOngoing(true) দিয়ে ভুলবশত নোটিফিকেশন সোয়াইপ-ফ্রিজ বন্ধ করুন (এটি আলাদা অপ্ট-ইন টগল করা যেতে পারে), যাতে অ্যাপ **হোমস্ক্রিনে গেলে কখনোই ফ্রিজ না হয়** এবং শুধুমাত্র **(ক) টাইমার শেষ**, **(খ) নোটিফিকেশন Freeze বাটন**, অথবা **(গ) টগল চালু থাকলে রিসেন্ট Clear All / টাস্ক রিমুভাল**—এই ৩টি ট্রিগারেই ফ্রিজ হয়।  
**টাইমআউট ক্ল্যাম্পিং ও স্টেল শর্টকাট বাগ:** SettingsScreen.kt ইউজারকে **১–৭২০ মিনিট** (১২ ঘণ্টা) পর্যন্ত টাইমআউট সেট করতে দেয়, কিন্তু TempLaunchService.kt হার্ডকোড করে **coerceIn(1, 180)** ক্ল্যাম্প করে দেয়। তার চেয়ে বড় বাগ হলো ShortcutHelper.createHomeShortcut() শর্টকাট বানানোর সময়কার EXTRA_TIMEOUT_MINUTES মান স্থায়ীভাবে শর্টকাটে বসিয়ে রাখে, আর ShortcutLauncherActivity.kt Settings-এর বর্তমান মান উপেক্ষা করে সেই পুরোনো মানটিই চালায়। তাই Settings-এ ৩০ মিনিট সেট করলেও পুরোনো শর্টকাট আগে সেভ থাকা ১৫ মিনিটেই চলে! সমাধান: শর্টকাটে পার-অ্যাপ ওভাররাইড না থাকলে সবসময় DataStore-এর বর্তমান timeoutMinutes ব্যবহার করুন। পাশাপাশি ১ সেকেন্ডের delay(1000L); currentSecs-- লুপ Doze মোডে ড্রিফট করে বলে expireAtElapsedMs = SystemClock.elapsedRealtime() + timeoutMs ব্যবহার করে একক delay(remainingMs) দিন। আরও লক্ষ্য করুন, Settings[span_9](start_span)[span_9](end_span)Screen.kt-এর showPersistentNotification ও optimizationProfile সুইচ দুটি বর্তমানে TempLaunchService.kt-এ কোথাও চেক করা হয় না—যেহেতু Android 14+ Foreground Service-এর জন্য নোটিফিকেশন বাধ্যতামূলক, তাই showPersistentNotification-কে "মিনিমাল সাইলেন্ট চ্যানেল বনাম বিস্তারিত কাউন্টডাউন কার্ড" হিসেবে কার্যকর করুন।  
### দৈনিক ব্যবহারের নতুন প্রিমিয়াম ফিচার  
অ্যাপটিকে দৈনন্দিন জীবনে আরও কার্যকর করতে চারটি উচ্চ-প্রভাবশালী আপগ্রেড যোগ করা যেতে পারে। প্রথমত, **Quick Profiles / Scenes:** অকার্যকর optimizationProfile-এর বদলে "Work", "Sleep/Battery Saver" ও "Social Burst" মোড যোগ করুন যাতে এক ট্যাপে নির্দিষ্ট গ্রুপের অ্যাপ একসাথে ফ্রিজ/আনফ্রিজ হয়। দ্বিতীয়ত, **Quick Settings Tile ও হোমস্ক্রিন উইজেট:** TileService ও একটি হালকা Glance উইজেট দিলে শর্টকাট খোঁজা ছাড়াই যেকোনো স্ক্রিন থেকে Pinned Folder খোলা যাবে। তৃতীয়ত, **Backup v4 (SAF + Atomic Restore):** বর্তমান BackupManager.kt ফাইলটি শুধু প্রাইভেট filesDir-এ রাখে (অ্যাপ আনইনস্টল করলেই হারিয়ে যায়), রিস্টোরের সময় **customAdbCommands বাদ দিয়ে দেয়**, ১৯টি আলাদা dataStore.edit কল করে, রিস্টোরের পর PinnedSnapshotCache আপডেট করে না এবং id = 0 অটো-জেনারেট প্রাইমারি কী থাকায় দুবার রিস্টোর করলে হিস্ট্রি লগ ডুপ্লিকেট হয়। Android-এর CreateDocument / OpenDocument (SAF) দিয়ে সরাসরি Downloads বা Google Drive-এ .json ব্যাকআপ ও একক অ্যাটোমিক রিস্টোর যুক্ত করুন। চতুর্থত, **Per-App Timeout ও OEM ডায়াগনস্টিকস:** ব্যাংকিং/OTP অ্যাপের জন্য ৩ মিনিট ও সোশ্যাল অ্যাপের জন্য ৩০ মিনিট সেট করার সুবিধা এবং Realme/ColorOS/Xiaomi/Samsung ফোনে ব্যাটারি কিল এড়ানোর ইন-অ্যাপ গাইড।  
## ৫. স্টেপ-বাই-স্টেপ অ্যাকশনেবল ইমপ্লিমেন্টেশন গাইড ও কোড স্নিপেট  
### অগ্রাধিকারভিত্তিক ফাইল পরিবর্তনের তালিকা  
| অগ্রাধিকার | ফাইল / এলাকা | মূল পরিবর্তন |  
|---|---|---|  
| P0 | AndroidManifest.xml | ShizukuProvider পারমিশন, enforceIntentFilter, ডেড পারমিশন অপসারণ |  
| P0 | TempLaunchService.kt | রেস-মুক্ত RecentsState, Chronometer IPC, coerceIn(1, 720) |  
| P0 | AppManagerRepository.kt | ভুয়া ফ্রিজ রিটার্ন বন্ধ, GE[span_52](start_span)[span_52](end_span)T_META_DATA অপসারণ, পিনড-ফার্স্ট |  
| P0 | ShortcutLauncherActivity.kt | আনম্যানেজড স্কোপ লিক ও স্টেল শর্টকাট টাইমআউট ফিক্স |  
| P0 | app/build.gradle.kts | keystore.properties, isMinifyEnabled = true, isShrinkResources = true |  
| P1 | FloatingFastConfig.kt (নতুন) | ফ্রেম-০ সিঙ্ক্রোনাস থিম/সাইজ ক্যাশ |  
| P1 | LightFloatingFolderView.kt | LazyVerticalGrid, remember(pkg) বিটম্যাপ, ডাবল DB কুয়েরি বন্ধ |  
| P1 | PinnedFolderOverlayService.kt | SupervisorJob, onDestroy ক্যান্সেল, API 31+ ব্লার |  
| P1 | ShizukuManager.kt + OpenAppShellService.kt | UserService বাইন্ডিং, exitProcess(0), নিরাপদ ProcessBuilder |  
| P1 | HomeViewModel.kt + PinnedAppCard.kt | ফ্রিজড অর্ডার বাগ ফিক্স, M3 ModalBottomSheet ও কনট্রাস্ট |  
| P1 | BackupManager.kt + UserPreferencesRepository.kt | অ্যাটোমিক রিস্টোর, customAdbCommands, SAF .json |  
| P2 | AppIconCache.kt + OpenAppApplication.kt | onTrimMemory, isLowRamDevice বাজেট, ডুপ্লিকেট init() বন্ধ |  
| P2 | SettingsScreen.kt + MainContainer.kt | navigationBarsPadding, বাটন র‍্যাপ, prof.take(4), LocalLifecycleOwner |  
| P2 | res/ ও public/assets/aistudio/ | ১৪টি আইকন, ৩৪টি অব্যবহৃত lib ও ২.৪২ MB রিপো ব্লট ক্লিনআপ |  
### ১. AndroidManifest.xml (সিকিউরিটি ও Android 16 আপগ্রেড)  
```xml  
<!-- অব্যবহৃত WAKE_LOCK ও RECEIVE_BOOT_COMPLETED সরিয়ে ফেলুন -->  
<!-- ঐচ্ছিক: শুধু Android 16 Live Updates পরীক্ষা করতে চাইলে রাখুন -->  
<uses-permission android:name="android.permission.POST_PROMOTED_NOTIFICATIONS" />

<application  
    android:name="com.studio.shizutools.OpenAppApplication"  
    android:intentMatchingFlags="enforceIntentFilter"  
    ... >

    <!-- জরুরি: INTERACT_ACROSS_USERS_FULL ছাড়া অন্য অ্যাপ অ্যাক্সেস করতে পারবে -->  
    <provider  
        android:name="rikka.shizuku.ShizukuProvider"  
        a[span_10](start_span)[span_10](end_span)ndroid:authorities="${applicationId}.shizuku"  
        android:multiprocess="false"  
        android:enabled="true"  
        android:exported="true"  
        android:permission="android.permission.INTERACT_ACROSS_USERS_FULL" />

    <!-- ডুপ্লিকেট ACTION_TEMP_LAUNCH শুধু ShortcutLauncherActivity-তে রাখুন -->  
</application>

```  
### ২. FloatingFastConfig.kt ও Overlay অপ্টিমাইজেশন  
ফ্রেম-০ তেই সঠিক উইন্ডো সাইজ ও থিম দিতে DataStore-এর পাশাপাশি নিচের সিঙ্ক্রোনাস সিঙ্গেলটনটি ব্যবহার করুন এবং LightFloatingFolderView-এর collectAsStateWithLifecycle(initialValue = ...)-এ পাস করুন:  
```kotlin  
package com.studio.shizutools.util

import android.content.Context  
import android.content.SharedPreferences

data class FloatingFastSnapshot(  
    val presetId: String = "DYNAMIC_MONET",  
    val widthDp: Int = 340,  
    val maxHeightDp: Int = 390,  
    val iconTi[span_12](start_span)[span_12](end_span)leDp: Int = 54,  
    val columns: Int = 3,  
    val opacity: Float = 0.72f,  
    val scrimDim: Float = 0.28f,  
    val headerTitle: String = "Pinned Apps",  
    val showSubtitle: Boolean = false,  
    val subtitleText: String = "Auto-freezes after launch",  
    val headerLayout: String = "STANDARD",  
    val cardPaddingDp: Int = 16,  
    val useDynamicColor: Boolean = true,  
    val customBgColor: Long = 0xFFF1F5F9  
)

object FloatingFastConfig {  
    private const val PREFS = "floating_fast_config"

    @Volatile  
    private var cached: FloatingFastSnapshot? = null

    fun warmUp(context: Context) {  
        if (cached != null) return  
        val p = context.applicationContext  
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)  
        cached = read(p)  
    }

    fun get(context: Context): FloatingFastSnapshot {  
        cached?.let { return it }  
        warmUp(context)  
        return cached ?: FloatingFastSnapshot()  
    }

    fun save(context: Context, snap: FloatingFastSnapshot) {  
        cached = snap  
        context.applicationContext  
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)  
            .edit()  
            .putString("preset", snap.presetId)  
            .putInt("w", snap.widthDp)  
            .putInt("h", snap.maxHeightDp)  
            .putInt("icon", snap.iconTileDp)  
            .putInt("col", snap.columns)  
            .putFloat("op", snap.opacity)  
            .putFloat("scrim", snap.scrimDim)  
            .putString("title", snap.headerTitle)  
            .putBoolean("showSub", snap.showSubtitle)  
            .putString("sub", snap.subtitleText)  
            .putString("layout", snap.headerLayout)  
            .putInt("pad", snap.cardPaddingDp)  
            .putBoolean("dyn", snap.useDynamicColor)  
            .putLong("bg", snap.customBgColor)  
            .apply()  
    }

    private fun read(p: SharedPreferences) = FloatingFastSnapshot(  
        presetId = p.getString("preset", "DYNAMIC_MONET") ?: "DYNAMIC_MONET",  
        widthDp = p.getInt("w", 340).coerceIn(280, 420),  
        maxHeightDp = p.getInt("h", 390).coerceIn(260, 600),  
        iconTileDp = p.getInt("icon", 54).coerceIn(44, 64),  
        columns = p.getInt("col", 3).coerceIn(3, 4),  
        opacity = p.getFloat("op", 0.72f).coerceIn(0.20f, 1.0f),  
        scrimDim = p.getFloat("scrim", 0.28f).coerceIn(0.0f, 0.65f),  
        headerTitle = p.getString("title", "Pinned Apps") ?: "Pinned Apps",  
        showSubtitle = p.getBoolean("showSub", false),  
        subtitleText = p.getString("sub", "Auto-freezes after launch")  
            ?: "Auto-freezes after launch",  
        headerLayout = p.getString("layout", "STANDARD") ?: "STANDARD",  
        cardPaddingDp = p.getInt("pad", 16).coerceIn(10, 24),  
        useDynamicColor = p.getBoolean("dyn", true),  
        customBgColor = p.getLong("bg", 0xFFF1F5F9)  
    )  
}

```  
PinnedFolderOverlayService.kt-এ স্কোপ লিক ফিক্স এবং লো-RAM সেফ হার্ডওয়্যার ব্লার (detachOverlayView()-কে stopSelf() থেকে আলাদা রাখুন যাতে onDestroy()-এ রিকার্সিভ কল না হয়):  
```kotlin  
private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager  
val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&  
    windowManager?.isCrossWindowBlurEnabled == true &&  
    !am.isLowRamDevice

if (canBlur) {  
    layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND  
    layoutParams.blurBehindRadius = (18 * resources.displayMetrics.density).toInt()  
}

private fun detachOverlayView() {  
    try {  
        overlayView?.let { if (it.isAttachedToWindow) windowManager?.removeViewImmediate(it) }  
    } finally {  
        overlayView = null  
        isOverlayShowing = false  
        lifecycleOwner?.onDestroy()  
        lifecycleOwner = null  
    }  
}

override fun onDestroy() {  
    detachOverlayView()  
    serviceScope.cancel()  
    super.onDestroy()  
}

```  
### ৩. TempLaunchService.kt (Chronometer, রেস-মুক্ত Recents ও ৭২০ মিনিট)  
```kotlin  
// আলাদা থ্রেড-সেফ ট্র্যাকার: countdown copy() কখনোই এটি ওভাররাইট করবে না  
private data class RecentsState(  
    var seenInRecents: Boolean = false,  
    var missingStreak: Int = 0  
)  
private val recentsTrackers = ConcurrentHashMap<String, RecentsState>()

// 180 মিনিটের বদলে Settings-এর সাথে মিল রেখে 1..720 মিনিট  
val safeMinutes = timeoutMinutes.coerceIn(1, 720)  
val expireAtElapsed = SystemClock.elapsedRealtime() + (safeMinutes * 60_000L)

// একক-ওয়েকআপ টাইমার: extend (+5m) হলে এই মেথড আবার কল করে নতুন expireAt বসান  
private fun launchCountdownJob(pkg: String, expireAtElapsedMs: Long) {  
    sessionJobs[pkg]?.cancel()  
    sessionJobs[pkg] = serviceScope.launch {  
        val remainMs = (expireAtElapsedMs - SystemClock.elapsedRealtime())  
            .coerceAtLeast(0L)  
        delay(remainMs)  
        if (activeSessions.containsKey(pkg)) {  
            freezeSession(pkg, reason = "AUTO_TIMEOUT")  
        }  
    }  
}

// ৯৯.৮৯% কম IPC: নেটিভ Android Chronometer নোটিফিকেশন  
// নোট: res/drawable/ic_stat_freeze.xml নামে একটি সলিড মনোক্রেম আইকন যোগ করুন  
val remainMs = (session.expireAtElapsedMs - SystemClock.elapsedRealtime())  
    .coerceAtLeast(0L)  
val builder = NotificationCompat.Builder(this, CHANNEL_ID)  
    .setContentTitle(session.appName)  
    .setContentText("Auto-freeze timer active")  
    .setSmallIcon(R.drawable.ic_stat_freeze)  
    .setOngoing(true) // ভুলবশত সোয়াইপে ফ্রিজ বন্ধ করবে  
    .setWhen(System.currentTimeMillis() + remainMs)  
    .setShowWhen(true)  
    .setUsesChronometer(true)  
    .setChronometerCountDown(true)  
    .setGroup(GROUP_KEY_TEMP_LAUNCH)

// ঐচ্ছিক Android 16 Live Update অপ্ট-ইন (সামারি নোটিফিকেশনে নয়)  
if (Build.VERSION.SDK_INT >= 36) {  
    val nmCompat = NotificationManagerCompat.from(this)  
    if (nmCompat.canPostPromotedNotifications()) {  
        builder.setRequestPromotedOngoing(true)  
    }  
}

```  
### ৪. AppIconCache.kt (লো-RAM বাজেট ও onTrimMemory)  
```kotlin  
object AppIconCache {  
    @Volatile  
    private var lruCache: LruCache<String, Bitmap>? = null

    fun init(context: Context) {  
        if (lruCache != null) return  
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager  
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()  
        val divisor = if (am.isLowRamDevice) 16 else 10  
        val cacheKb = (maxKb / divisor).coerceIn(2048, 16 * 1024)  
        lruCache = object : LruCache<String, Bitmap>(cacheKb) {  
            override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024  
        }  
    }

    fun get(pkg: String): Bitmap? = lruCache?.get(pkg)

    fun put(pkg: String, bmp: Bitmap) {  
        if (!bmp.isRecycled) lruCache?.put(pkg, bmp)  
    }

    fun onTrimMemory(level: Int) {  
        val cache = lruCache ?: return  
        when {  
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> cache.evictAll()  
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ->  
                cache.trimToSize(cache.size() / 2)  
        }  
    }  
}

```  
OpenAppApplication-এ FloatingFastConfig.warmUp(this) ও AppIconCache.init(this) কল করুন এবং override fun onTrimMemory(level: Int)-এ AppIconCache.onTrimMemory(level) যুক্ত করুন।  
### ৫. OpenAppShellService.kt (নিরাপদ ProcessBuilder ও exitProcess)  
শেল-পার্সিং (sh -c) বাদ দিয়ে সরাসরি আর্গুমেন্ট অ্যারে পাস করলে ইনজেকশন ঝুঁকি ও ওভারহেড উভয়ই কমে (এবং ShizukuManager-এ bindUserService দিয়ে এটি যুক্ত করতে হবে):  
```kotlin  
class OpenAppShellService : IOpenAppShellService.Stub() {  
    override fun destroy() {  
        exitProcess(0)  
    }

    private fun runCmd(vararg args: String): Pair<Int, String> {  
        return try {  
            val proc = ProcessBuilder(*args)  
                .redirectErrorStream(true)  
                .start()  
            val out = proc.inputStream.bufferedReader().use { it.readText() }  
            proc.waitFor() to out.trim()  
        } catch (t: Throwable) {  
            -1 to (t.message ?: "exec error")  
        }  
    }

    override fun setPackageEnabled(packageName: String, enabled: Boolean): Int {  
        val pkg = packageName.replace(Regex("[^a-zA-Z0-9._]"), "")  
        if (pkg.isBlank()) return -1  
        return if (enabled) runCmd("pm", "enable", pkg).first  
        else runCmd("pm", "disable-user", "--user", "0", pkg).first  
    }

    override fun forceStopPackage(packageName: String): Int {  
        val pkg = packageName.replace(Regex("[^a-zA-Z0-9._]"), "")  
        if (pkg.isBlank()) return -1  
        return runCmd("am", "force-stop", pkg).first  
    }

    override fun readRecentsDump(): String =  
        runCmd("dumpsys", "activity", "recents").second  
}

```  
AppManagerRepository.kt-এর freezeApp() ও unfreezeApp() থেকে || !ShizukuManager.isServiceRunning.value শর্তটি মুছে দিন:  
```kotlin  
suspend fun freezeApp(packageName: String, appName: String): Boolean =  
    withContext(Dispatchers.IO) {  
        val res = ShizukuManager.freezeApp(packageName)  
        if (!res.success) return@withContext false  
        appDao.updateFreezeState(packageName, true)  
        freezeHistoryDao.insertHistory(  
            FreezeHistoryEntity(packageName = packageName, appName = appName, action = "FREEZE")  
        )  
        true  
    }

```  
### ৬. HomeViewModel.kt ফ্রিজড অর্ডার বাগ ফিক্স  
```kotlin  
private val _pendingOrderPkgs = MutableStateFlow<List<String>?>(null)

// combine ব্লকে সবসময় লাইভ dbPinnedList-কে অর্ডার অনুযায়ী সাজান:  
val pinnedAppsList = _pendingOrderPkgs.value?.let { order ->  
    val map = dbPinnedList.associateBy { it.packageName }  
    order.mapNotNull { map[it] } + dbPinnedList.filter { it.packageName !in order }  
} ?: dbPinnedList

fun movePinnedApp(fromIndex: Int, toIndex: Int) {  
    val current = uiState.value.pinnedApps.map { it.packageName }.toMutableList()  
    if (fromIndex in current.indices && toIndex in current.indices && fromIndex != toIndex) {  
        current.add(toIndex, current.removeAt(fromIndex))  
        _pendingOrderPkgs.value = current  
    }  
}

fun onDragFinished() {  
    val finalOrder = _pendingOrderPkgs.value ?: return  
    viewModelScope.launch(Dispatchers.IO) {  
        repository.updatePinnedAppsOrder(finalOrder)  
        _pendingOrderPkgs.value = null  
    }  
}

```  
### ৭. app/build.gradle.kts (সিকিউর রিলিজ সাইনিং ও R8 শ্রিংকিং)  
.gitignore-এ অবশ্যই keystore.properties ও *.jks যুক্ত রাখুন:  
```kotlin  
import java.util.Properties

val ksProps = Properties().apply {  
    val f = rootProject.file("keystore.properties")  
    if (f.exists()) f.inputStream().use { load(it) }  
}

android {  
    signingConfigs {  
        create("release") {  
            val path = ksProps.getProperty("storeFile")  
            if (!path.isNullOrBlank()) {  
                storeFile = file(path)  
                storePassword = ksProps.getProperty("storePassword")  
                keyAlias = ksProps.getProperty("keyAlias")  
                keyPassword = ksProps.getProperty("keyPassword")  
            }  
        }  
    }  
    buildTypes {  
        release {  
            isMinifyEnabled = true  
            isShrinkResources = true  
            signingConfig = signingConfigs.getByName("release")  
            proguardFiles(  
                getDefaultProguardFile("proguard-android-optimize.txt"),  
                "proguard-rules.pro"  
            )  
        }  
    }  
}

```  
proguard-rules.pro-এ OpenAppShellService ও IOpenAppShellService রাখার রুল যোগ করুন এবং অব্যবহৃত coil.** মুছে ফেলুন।  
### AI কোডিং এজেন্টের জন্য রেডি-টু-পেস্ট প্রম্পট  
একবারে পুরো অ্যাপ বদলাতে দিলে AI এজেন্ট (ChatGPT/Claude/Cursor) প্রায়ই ভুল করে। নিচের **৩টি আলাদা ধাপে** কপি-পেস্ট করে কাজ করান।  
#### প্রম্পট ১: সিকিউরিটি, বাগ ফিক্স ও TempLaunchService  
Open App (com.studio.shizutools / com.studio.openapp) রিপোতে নিচের P0 ফিক্সগুলো করো:  
1. AndroidManifest.xml: ShizukuProvider-এ  
   android:permission="android.permission.INTERACT_ACROSS_USERS_FULL" যোগ করো,  
   <application>-এ android:intentMatchingFlags="enforceIntentFilter" দাও,  
   অব্যবহৃত WAKE_LOCK ও RECEIVE_BOOT_COMPLETED সরাও, এবং MainActivity থেকে  
   ডুপ্লিকেট ACTION_TEMP_LAUNCH সরাও।  
2. TempLaunchService.kt: SupervisorJob + onDestroy cancel দাও;  
   seenInRecents/missingStreak আলাদা ConcurrentHashMap<String, RecentsState>-এ  
   সরাও যাতে countdown copy() ওভাররাইট না করে; 1 সেকেন্ড notify লুপ বাদ দিয়ে  
   expireAtElapsedMs + NotificationCompat Chronometer ব্যবহার করো;  
   coerceIn(1, 180) বদলে coerceIn(1, 720) করো; setOngoing(true) দাও;  
   dumpsys activity recents পার্সিং শুধুমাত্র Task ব্লকে সীমাবদ্ধ করো।  
3. ShortcutLauncherActivity.kt ও PinnedFolderActivity.kt: আনম্যানেজড  
   CoroutineScope লিক দূর করো, অব্যবহৃত appIconDrawable সরাও, এবং স্টেল  
   শর্টকাট timeout-এর বদলে UserPreferencesRepository-এর লাইভ timeout ব্যবহার করো।  
4. AppManagerRepository.kt: freezeApp/unfreezeApp-এ  
   || !ShizukuManager.isServiceRunning.value মুছে সত্যিকারের success রিটার্ন করো।  
5. HomeViewModel.kt: _customPinnedAppsOrder বদলে pendingOrderPkgs ব্যবহার করে  
   onDragFinished()-এ Room DB আপডেট ও null করো। HomeScreen-এ  
   rememberUpdatedState ব্যবহার করো।  
   পরিবর্তিত ফাইল ও টেস্ট রেজাল্টের তালিকা দাও।  
#### প্রম্পট ২: জিরো-লোড ফ্লোটিং উইন্ডো ও পারফরম্যান্স  
ফ্লোটিং উইন্ডোতে সাইজ জাম্প ও লো-RAM ডিভাইসের ল্যাগ দূর করো:  
1. FloatingFastConfig.kt বানাও (volatile RAM snapshot + SharedPreferences)  
   এবং OpenAppApplication.onCreate()-এ warmUp() করো। প্রতিটি DataStore সেটিংস  
   আপডেটে FloatingFastConfig.save() সিঙ্ক করো।  
2. LightFloatingFolderView.kt: প্রথম ফ্রেমে FloatingFastConfig ব্যবহার করে  
   সরাসরি টার্গেট সাইজ ও থিম রেন্ডার করো; ডাবল getAllApps().first() বন্ধ করো;  
   Column+chunked বদলে LazyVerticalGrid ব্যবহার করো; আইকন বিটম্যাপ  
   remember(pkg) দিয়ে ক্যাশ করো।  
3. PinnedFolderOverlayService.kt: SupervisorJob + detachOverlayView + onDestroy  
   cancel, এবং API 31+ ও isCrossWindowBlurEnabled ও !isLowRamDevice শর্তে  
   FLAG_BLUR_BEHIND / blurBehindRadius দাও।  
4. AppIconCache.kt: isLowRamDevice অনুযায়ী ক্যাশ সীমা কমাও এবং  
   OpenAppApplication.onTrimMemory()-এর সাথে যুক্ত করো (API 34+ >= তুলনা)।  
5. FloatingThemeSettingsCard.kt: সব স্লাইডারে onValueChangeFinished দিয়ে  
   ডিস্ক রাইট ডিবাউন্স করো।  
#### প্রম্পট ৩: Material 3, Android 16 ইনসেট ও ক্লিনআপ  
UI ও বিল্ড সিস্টেম আধুনিকায়ন করো:  
1. MainContainer.kt ও SettingsScreen.kt: Settings ওপেন থাকলে  
   navigationBarsPadding নিশ্চিত করো, HomeScreen-এর বাড়তি 90.dp কমাও,  
   LocalLifecycleOwner ও Icons.AutoMirrored.Filled.ArrowBack আপডেট করো।  
2. AppsScreen.kt: ডিফল্ট "User Apps Only" ফিল্টার টগল ও Swipe-to-Freeze যোগ করো।  
3. PinnedAppCard ও ActiveTempSessionsCard: পুরোনো DropdownMenu বদলে  
   surfaceContainerHigh রাউন্ডেড ModalBottomSheet দাও, ডার্ক মোডে  
   Frozen/Active স্ট্যাটাস ডট কনট্রাস্ট বাড়াও, এবং ড্যাশবোর্ডে Freeze All Active চিপ দাও।  
4. SettingsScreen.kt ও BackupManager.kt: Backup/Copy JSON/Share/Restore  
   বাটনে maxLines=1, softWrap=false ও FlowRow দাও; prof.take(4) ("BALA") ফিক্স করো;  
   হার্ডকোডেড ভার্সন বদলে BuildConfig.VERSION_NAME দেখাও; হিস্ট্রি LazyColumn-এ key দাও;  
   BackupManager-এ একক অ্যাটোমিক restoreAll(), customAdbCommands রিস্টোর,  
   PinnedSnapshotCache রিফ্রেশ ও SAF JSON Export/Import দাও।  
5. libs.versions.toml থেকে ৩৪টি অব্যবহৃত lib, রুট gradle থেকে ৩টি অব্যবহৃত  
   প্লাগইন, অব্যবহৃত work-runtime-ktx, ১৪টি ডুপ্লিকেট ৪১ KB আইকন ও  
   public/assets/aistudio/ ক্লিনআপ করো।  
6. app/build.gradle.kts-এ release বিল্ডে isMinifyEnabled=true,  
   isShrinkResources=true ও keystore.properties ভিত্তিক সাইনিং সেট করো।  
### রিলিজ ও ভেরিফিকেশন চেকলিস্ট  
* [ ] **Android 16 (API 36) টেস্ট:** SettingsScreen-এর নিচের কার্ড নেভিগেশন বারের নিচে ঢাকছে না এবং ব্যাক সোয়াইপ কাজ করছে।  
* [ ] **ফ্লোটিং উইন্ডো জাম্প টেস্ট:** হোমস্ক্রিন শর্টকাট চাপলে প্রথম ফ্রেমেই পূর্ণ কাস্টম সাইজ ও সঠিক থিম খুলছে—কোনো ছোট→বড় জাম্প নেই।  
* [ ] **Auto-Freeze ৩-ট্রিগার টেস্ট:** ফ্লোটিং উইন্ডো থেকে অ্যাপ খুলে হোমস্ক্রিনে গেলে এটি **Enabled** থাকছে; একমাত্র Timer End, Notification **Freeze**, বা Recent **Clear All** দিলেই ফ্রিজ হচ্ছে।  
* [ ] **টাইমআউট সিঙ্ক টেস্ট:** Settings-এ ৩০ মিনিট সেট করলে নতুন ও পুরোনো উভয় শর্টকাটেই ৩০:০০ কাউন্টডাউন শুরু হচ্ছে।  
* [ ] **16 KB পেজ সাইজ যাচাই:** ১ ফেব্রুয়ারি ২০২৭ ডেডলাইনের আগে রিলিজ AAB/APK-কে APK Analyzer-এ খুলে সব নেটিভ .so লাইব্রেরির অ্যালাইনমেন্ট পরীক্ষা করা।  
* [ ] মেমোরি ও স্টার্ট-আপ প্রোফাইলিং: ডিবাগে LeakCanary দিয়ে Service/Activity লিক শূন্য নিশ্চিত করা এবং ২–৪ GB বাজেট ডিভাইসে Macrobenchmark দিয়ে Baseline Profile তৈরি করা।  
* [ ] **সিকিউরিটি যাচাই:** ShizukuProvider-এ INTERACT_ACRO[span_54](start_span)[span_54](end_span)SS_USERS_FULL নিশ্চিত করা এবং debug.keystore-বিহীন সাইনড রিলিজ APK বিল্ড করা।