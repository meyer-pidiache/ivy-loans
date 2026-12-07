plugins {
    id("ivy.feature")
}

android {
    namespace = "com.ivy.ui"
}

dependencies {
    implementation(projects.shared.base)
    implementation(projects.shared.domain)
    // The drawables reference ?attr/colorControlNormal, so keep AppCompat available
    // to consumers that verify their merged resources (e.g. temp:old-design).
    api(libs.appcompat.activity)
}