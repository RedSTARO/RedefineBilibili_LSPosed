-dontwarn io.github.libxposed.annotation.**
-dontwarn androidx.annotation.**
-repackageclasses 'com.redstar.redefinebili.internal'
-keep,allowoptimization public class com.redstar.redefinebili.BiliModule {
    public <init>();
    public void onModuleLoaded(...);
    public void onPackageReady(...);
}
