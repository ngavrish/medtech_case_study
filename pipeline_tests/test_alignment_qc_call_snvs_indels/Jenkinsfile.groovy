
// cluster and namespace values, should be defined without `def` prefix so they are available for agent description
KUBE_CLUSTER_NAME    = ''
KUBE_NAMESPACE       = ''
KUBE_SERVICE_ACCOUNT = ""

pipeline {
    parameters {
        choice(
            name: 'TEST_CASE_FILTER',
            choices: [
                'val1',
                'val2',
                'val3'
            ],
            description: 'Run on specific testcase'
        )
        string(name: 'PIPELINE_BRANCH_NAME', defaultValue: "dev", description: 'Pipeline branch name')
        string(
            name: 'PIPELINE_BRANCH_BUILD_NUMBER',
            defaultValue: "latest",
            description: '.'
        )
    }
    triggers {
        parameterizedCron(env.BRANCH_NAME == "dev" ? """
            * * * *
        """: "")
    }
    agent none
    stages {
        stage('BuildAndTest') {
            matrix {
                agent {
                    kubernetes {
                        cloud KUBE_CLUSTER_NAME
                        namespace KUBE_NAMESPACE
                        serviceAccount KUBE_SERVICE_ACCOUNT
                        yaml readTrusted("sub_job_pod_specs.yaml")
                        defaultContainer 'sub-job-container'
                    }
                }
                when {
                    anyOf {
                        expression { params.TEST_CASE_FILTER == 'all' }
                        expression { params.TEST_CASE_FILTER == env.TESTCASE }
                    }
                }
                axes {
                    axis {
                        // list of testcases
                        name 'TESTCASE'
                        // new testcases should be added below
                        values "val1", "val2" //,
                    }
                }

                stages {
                    stage('Run pipeline testing') {
                        steps {
                            script {
                                def groovyModule = load "test_alignment_qc_call_snvs_indels.groovy"
                                groovyModule.buildJob("${TESTCASE}", "${KUBE_CLUSTER_NAME}", "${KUBE_NAMESPACE}", "${KUBE_SERVICE_ACCOUNT}")
                            }
                        }
                    }
                }
            }
        }
    }
}
