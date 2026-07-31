// Pipeline déclaratif.
//
// Le découpage en étapes n'est pas décoratif : il donne un point d'échec lisible
// dans l'interface Jenkins. Quand le build casse, on voit immédiatement si c'est
// la compilation, un test unitaire ou l'image Docker.

pipeline {

    agent any

    tools {
        jdk 'jdk-21'
        maven 'maven-3.9'
    }

    options {
        timestamps()
        buildDiscarder(logRotator(numToKeepStr: '20'))
        timeout(time: 20, unit: 'MINUTES')
        disableConcurrentBuilds()
    }

    environment {
        IMAGE = "legaldoc-pipeline"
    }

    stages {

        stage('Compilation') {
            steps {
                sh 'mvn -B -ntp clean compile'
            }
        }

        stage('Tests') {
            steps {
                sh 'mvn -B -ntp test'
            }
            post {
                always {
                    // Publié même en cas d'échec, sinon on perd le détail des
                    // tests rouges qui est justement ce qu'on veut lire.
                    junit allowEmptyResults: false, testResults: 'target/surefire-reports/*.xml'
                }
            }
        }

        stage('Paquetage') {
            steps {
                sh 'mvn -B -ntp package -DskipTests'
                archiveArtifacts artifacts: 'target/*.jar', fingerprint: true
            }
        }

        stage('Image Docker') {
            when {
                branch 'main'
            }
            steps {
                sh 'docker build -t ${IMAGE}:${BUILD_NUMBER} -t ${IMAGE}:latest .'
            }
        }
    }

    post {
        success {
            echo "Build ${env.BUILD_NUMBER} au vert."
        }
        failure {
            echo "Build ${env.BUILD_NUMBER} en échec, voir l'étape rouge ci-dessus."
        }
        cleanup {
            cleanWs()
        }
    }
}
