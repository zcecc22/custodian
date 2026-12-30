# The app is only made smaller. Its names stay, so that an error report can be read by anyone.
-dontobfuscate

# Bouncy Castle finds its algorithms by class name
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.jce.provider.** { *; }

# Parts of Bouncy Castle that Android doesn't have, and that nothing here uses
-dontwarn javax.naming.**
