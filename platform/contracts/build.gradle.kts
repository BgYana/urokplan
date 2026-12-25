plugins {
    alias(libs.plugins.kotlin.jvm)
    id("urokplan.jvm-conventions")
    `java-library`
    id("com.google.protobuf") version "0.9.5"
}

dependencies {
    api(libs.protobuf.java)
    api(libs.grpc.protobuf)
    api(libs.grpc.stub)
    compileOnly("javax.annotation:javax.annotation-api:1.3.2")
}

protobuf {
    protoc {
        artifact =
            libs.protobuf.protoc
                .get()
                .toString()
    }
    plugins {
        create("grpc") {
            artifact =
                libs.grpc.protoc.gen.java
                    .get()
                    .toString()
        }
    }
    generateProtoTasks { all().configureEach { plugins { create("grpc") } } }
}
