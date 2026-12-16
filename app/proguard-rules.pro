# Add project specific ProGuard rules here.

# Google sign-in through Credential Manager in minified builds
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
