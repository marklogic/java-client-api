def runGradle(String arguments) {
    catchError(buildResult: 'UNSTABLE', stageResult: 'FAILURE') {
        dir('java-client-api') {
            sh """#!/bin/bash
                set -e
                export PATH="\$JAVA_HOME/bin:\$PATH"
                ./gradlew ${arguments}
            """
        }
    }
}

pipeline {
    // Replace with a dedicated agent running a disposable MarkLogic instance.
    agent { label 'ml-r8-clt03' }

    options {
        checkoutToSubdirectory 'java-client-api'
    }

    parameters {
        booleanParam(
            name: 'CONFIRM_DISPOSABLE_MARKLOGIC',
            defaultValue: false,
            description: 'Confirm the agent has a disposable MarkLogic test instance'
        )
        choice(
            name: 'JAVA_VERSION',
            choices: ['JAVA17', 'JAVA21'],
            description: 'Java version'
        )
    }

    environment {
        PLATFORM = 'linux/amd64'
        MARKLOGIC_INSTALL_CONVERTERS = 'true'
    }

    stages {
        stage('Prepare isolated Gradle home') {
            steps {
                script {
                    if (!params.CONFIRM_DISPOSABLE_MARKLOGIC) {
                        error('A disposable MarkLogic test instance is required.')
                    }

                    env.JAVA_HOME = params.JAVA_VERSION == 'JAVA21'
                        ? '/home/builder/java/jdk-21.0.1'
                        : '/home/builder/java/jdk-17.0.2'
                    env.JAVA_HOME_DIR = env.JAVA_HOME

                    env.GRADLE_USER_HOME = sh(
                        script: 'mktemp -d "$WORKSPACE/gradle-isolation-${BUILD_NUMBER}-XXXXXX"',
                        returnStdout: true
                    ).trim()
                }

                sh '''
                    set -eu
                    test ! -e "$GRADLE_USER_HOME/gradle.properties"
                    echo "Fresh Gradle home: $GRADLE_USER_HOME"
                '''
            }
        }

        stage('Prepare test application') {
            steps {
                dir('java-client-api') {
                    sh '''#!/bin/bash
                        set -e
                        export PATH="$JAVA_HOME/bin:$PATH"

                        ./gradlew -i mlWaitTillReady
                        ./gradlew -i mlWaitTillReady
                        ./gradlew mlTestConnections
                        ./gradlew -i mlDeploy mlReloadSchemas
                    '''
                }
            }
        }

        stage('Build') {
            steps {
                script {
                    runGradle('clean build -x test')
                }
            }
        }

        stage('Client tests') {
            steps {
                script {
                    runGradle('marklogic-client-api:test')
                    runGradle('ml-development-tools:test')
                }
            }
        }

        stage('Functional tests') {
            steps {
                script {
                    runGradle('mlDeploy -PmlForestDataDirectory=/space')
                    runGradle('marklogic-client-api-functionaltests:runFragileTests')
                    runGradle('marklogic-client-api-functionaltests:runFastFunctionalTests')
                    runGradle('marklogic-client-api-functionaltests:runSlowFunctionalTests')
                }
            }
        }

        stage('Javadoc') {
            steps {
                script {
                    runGradle('javadoc')
                }
            }
        }
    }

    post {
        always {
            junit allowEmptyResults: true, testResults: '**/build/**/TEST*.xml'
        }
    }
}
