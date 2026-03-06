import groovy.text.SimpleTemplateEngine

/**
 * Gets pod yaml template and a list of variables, then returns pod description with interpolated values
 *
 * @param templateTokenized: pod yaml template which can take variables
 * @param variables: variables to pass to templateTokenized
 * @return a multiline string with pod description
 */
@NonCPS
def parseTemplate(String templateTokenized, Map variables) {
    def groovy_template_engine = new SimpleTemplateEngine()
    def tokenizedVariables = variables.withDefault{x -> "\${$x}"};  // convert [KEY: val] to [${KEY}: val]
    return groovy_template_engine.createTemplate(templateTokenized).make(tokenizedVariables).toString()
}

/*
Constructs the Docker tag to use for this build from the branch it was kicked off from. It is hardcoded to take the
"_latest" image from this branch as we always want to run the most recent version of this image in Jenkins. By
constructing it here, it allows the build to find the Docker image from the branch that is kicked off in Jenkins without
having to pass it in as a parameter to the build.
This is done as a function outside of the pipeline {} declaration as Jenkins cannot read custom environment variables
before the Kubernetes pod has started up.
*/
def getDockerTagFromBranch() {
    return "${env.BRANCH_NAME.replaceAll(/(\/|-|%2F)/, '_')}"
}

/**
 * Builds a slack-formatted message with test results.
 *
 * @param is_success: if True, generates a message with successful results; if False, marks message as failed
 * @return a multiline string with test results
 */
def buildSlackMessage(Boolean is_success) {
    def iconMark = is_success ? ':heavy_check_mark:' : ':x:'
    def resultText = is_success ? 'completed successfully' : 'failed'
    def paramDescription = params.DESCRIPTION == "" ? "" : "\n${params.DESCRIPTION}"
    return """
${iconMark} - `${TEST_NAME}` ${resultText} (<${env.BUILD_URL}|Build #${env.BUILD_NUMBER}>)
```
Test branch:      ${env.BRANCH_NAME}
Pipeline branch:  ${params.PIPELINE_IMAGE_TAG.replaceAll('_latest', '')}
Duration:         ${currentBuild.durationString.minus(' and counting')}${paramDescription}
```
"""
}

// working dir should point to the PV
def DATA_DIR = "/working_dir"
def WORK_LOGS_DIR = "${DATA_DIR}/logs"
def PIPELINE_TIMINGS_FILE = "${DATA_DIR}/wall_time.log"

// default PVC
def PERSISTENT_VOLUME_CLAIM = ""

// default memory, CPU limits and dynamicPVC size
def LIMITS_CPU = ""
def LIMITS_MEMORY = ""
def REQUESTS_CPU = ""
def REQUESTS_MEMORY = ""
def REQUESTS_SIZE_PVC = ""

/*
The YAML definition of the Kubernetes pod that will run the tests.
Uses `parseTemplate` function to create a pod description with custom parameters.
*/
def podYaml() {
    return parseTemplate(
                readTrusted("specs.yaml"),
                [
                    "KUBE_NAMESPACE": "${params.KUBE_NAMESPACE}",
                    "KUBE_CLUSTER_NAME": "${params.KUBE_CLUSTER_NAME}",
                    "SERVICE_ACCOUNT": "${params.KUBE_SERVICE_ACCOUNT}",
                    "TEST_NAME": "${params.TEST_NAME.replaceAll('_', '-')}",
                    "IMAGE_NAME": "${params.PIPELINE_IMAGE_NAME}",
                    "IMAGE_TAG": "${params.PIPELINE_IMAGE_TAG}",
                    "LIMITS_CPU": "${params.LIMITS_CPU}",
                    "LIMITS_MEMORY": "${params.LIMITS_MEMORY}",
                    "REQUESTS_CPU": "${params.REQUESTS_CPU}",
                    "REQUESTS_MEMORY": "${params.REQUESTS_MEMORY}",
                    "TESTING_DOCKER_TAG": "${getDockerTagFromBranch()}",
                    "NODE_SELECTOR": "${params.NODE_SELECTOR}",
                    "PERSISTENT_VOLUME_CLAIM": "${params.PERSISTENT_VOLUME_CLAIM}",
                ]
            ).toString()
}

pipeline {
    parameters {
        string(
            name: 'PIPELINE_IMAGE_NAME',
            defaultValue: '',
            description: 'The image name containing a pipeline job.'
        )
        string(
            name: 'PIPELINE_IMAGE_TAG',
            defaultValue: "",
            description: 'The image tag for a pipeline job.'
        )
        string(
            name: 'OUTPUT_VCF',
            defaultValue: '',
            description: 'VCF file produced by a pipeline.'
        )
        string(
            name: 'OUTPUT_JSON',
            defaultValue: '',
            description: 'JSON file produced by a pipeline.'
        )
        string(
            name: 'TRUTH_VCF',
            defaultValue: '',
            description: 'The expected VCF output file of a pipeline job used for assertion.'
        )
        string(
            name: 'TRUTH_JSON',
            defaultValue: '',
            description: 'The expected JSON output file of a pipeline job used for assertion.'
        )
        string(
            name: 'EXCLUDE_VARIANT_COLUMNS',
            defaultValue: '',
            description: '.'
        )
        string(
            name: 'PIPELINE_RUN_COMMAND',
            defaultValue: '',
            description: 'The pipeline starting command'
        )
        string(
            name: 'TEST_NAME',
            defaultValue: '',
            description: 'The test name'
        )
        choice(
            name: 'COMPARISON_TYPE_VCF',
            choices: [
                'full_diff',
                'diff_without_headers',
                'diff_keep_congenica_headers'
            ],
            description: 'Comparison type which is used to compare output and truth VCF files.'
        )
        choice(
            name: 'COMPARISON_TYPE_JSON',
            choices: [
                'diff_json',
                'diff_json_without_timestamps'
            ],
            description: 'Comparison type which is used to compare output and truth JSON files.'
        )
        choice(
            name: 'PIPELINE_TYPE',
            choices: [],
            description: 'Pipeline type used to locate files for pipeline processing.'
        )
        choice(
            name: '-',
            choices: [],
            description: 'Genome assembly'
        )
        choice(
            name: 'NODE_SELECTOR',
            choices: [],
            description: 'Node Selector'
        )
        string(
            name: 'LIMITS_CPU',
            defaultValue: "${LIMITS_CPU}",
            description: "limited CPU resource"
        )
        string(
            name: 'LIMITS_MEMORY',
            defaultValue: "${LIMITS_MEMORY}",
            description: "limited memory resource"
        )
        string(
            name: 'REQUESTS_CPU',
            defaultValue: "${REQUESTS_CPU}",
            description: "requested CPU resource"
        )
        string(
            name: 'REQUESTS_MEMORY',
            defaultValue: "${REQUESTS_MEMORY}",
            description: "requested memory resource"
        )
        string(
            name: 'REQUESTS_SIZE_PVC',
            defaultValue: "${REQUESTS_SIZE_PVC}",
            description: "requested dynamicPVC size"
        )
        booleanParam(
            name: 'SAVE_LOGS_DIR',
            defaultValue: true,
            description: 'Tick this checkbox to save logs directory'
        )
        string(
            name: 'DESCRIPTION',
            defaultValue: "",
            description: "Description of pipeline job"
        )
        string(
            name: 'PERSISTENT_VOLUME_CLAIM',
            defaultValue: "${PERSISTENT_VOLUME_CLAIM}",
            description: 'PVC to mount'
        )
        string(
            name: 'KUBE_CLUSTER_NAME',
            defaultValue: "",
            description: "Cluster to use for pipeline tests"
        )
        string(
            name: 'KUBE_NAMESPACE',
            defaultValue: "",
            description: "Namespace to run pipeline tests in"
        )
        string(
            name: 'KUBE_SERVICE_ACCOUNT',
            defaultValue: "",
            description: "Service account to use for pipeline tests"
        )
        booleanParam(
            name: 'SEND_METRICS',
            defaultValue: false,
            description: 'Tick this checkbox to send pipeline benchmark data to the test metrics service.'
        )
    }
    agent {
        kubernetes {
            cloud KUBE_CLUSTER_NAME
            namespace KUBE_NAMESPACE
            serviceAccount KUBE_SERVICE_ACCOUNT
            workspaceVolume dynamicPVC(
                accessModes: 'ReadWriteOnce',
                requestsSize: "${params.REQUESTS_SIZE_PVC}",
                storageClassName: ''
            )
            yaml podYaml()
            defaultContainer ''
        }
    }
    environment {
        SAPIENTIA_ASSEMBLY            = "${params.ASSEMBLY}"
        PIP_KUBE_NAMESPACE            = "${params.KUBE_NAMESPACE}"
        PIP_TEST_METRICS_SERVICE_URL  = ""
        SLACK_CHANNEL                 = ""
        GENOMONCOLOGY_TOKEN           = credentials("genomoncology_token")
        GENOMONCOLOGY_BASE_URL        = credentials("genomoncology_base_url")
    }
    stages {
        stage("Download Test Data from DVC and write to the PV") {
            steps {
                container('rt-pipeline-testing') {
                    sh """
                    poetry run python -m verification_testing.src.download_cli --folder-path ${params.TEST_NAME} \
                                                                               --assembly-type ${params.ASSEMBLY} \
                                                                               --pipeline-type ${params.PIPELINE_TYPE}
                    """
                }
            }

        }
        stage("Run Pipeline: Start input file processing.") {
            steps {
                container('pipeline-process') {
                    echo "Started to process input file(s)"
                    sh "date +%s.%N >> ${PIPELINE_TIMINGS_FILE}"
                    sh "${params.PIPELINE_RUN_COMMAND}"
                    sh "date +%s.%N >> ${PIPELINE_TIMINGS_FILE}"
                    sh "ls -l ${DATA_DIR}"
                }
            }
        }
        stage("Validate VCF from Pipeline") {
            steps {
                container('rt-pipeline-testing') {
                    script {
                        test_folder_contents = sh (
                            script: "ls -lh ${DATA_DIR}",
                            returnStdout: true
                        ).trim()
                        if ((test_folder_contents.contains(params.TRUTH_VCF)) && (params.OUTPUT_VCF != '')) {
                            echo "Validate VCF from pipeline"
                            String exclude_column_names_commandline_parameter = ''
                            if (params.EXCLUDE_VARIANT_COLUMNS != '') {
                                exclude_column_names_commandline_parameter = "--exclude-column-names ${params.EXCLUDE_VARIANT_COLUMNS}"
                            }
                            sh """
                            poetry run python -m verification_testing.src.comparison_cli --comparison-type ${params.COMPARISON_TYPE_VCF} \
                                                                                         --truth-name ${params.TRUTH_VCF} \
                                                                                         --output-name ${params.OUTPUT_VCF} \
                                                                                         ${exclude_column_names_commandline_parameter}
                            """
                            sh "ls -lh ${DATA_DIR}"
                        }
                    }
                }
            }
        }
        stage("Validate JSON from Pipeline") {
            steps {
                container('rt-pipeline-testing') {
                    script {
                        test_folder_contents = sh (
                            script: "ls -lh ${DATA_DIR}",
                            returnStdout: true
                        ).trim()
                        if ((test_folder_contents.contains(params.TRUTH_JSON)) && (params.OUTPUT_JSON != '')) {
                            echo "Validate JSON from pipeline"
                            String exclude_column_names_commandline_parameter = ''
                            if (params.EXCLUDE_VARIANT_COLUMNS != '') {
                                exclude_column_names_commandline_parameter = "--exclude-column-names ${params.EXCLUDE_VARIANT_COLUMNS}"
                            }
                            sh """
                            poetry run python -m verification_testing.src.comparison_cli --comparison-type ${params.COMPARISON_TYPE_JSON} \
                                                                                        --truth-name ${params.TRUTH_JSON} \
                                                                                        --output-name ${params.OUTPUT_JSON} \
                                                                                        ${exclude_column_names_commandline_parameter}
                            """
                            sh "ls -lh ${DATA_DIR}"
                        }
                    }
                }
            }
        }
        stage("Send pipeline metrics") {
            when {
                expression {
                    params.SEND_METRICS == true
                }
            }
            steps {
                container('rt-pipeline-testing') {
                    echo "Sending benchmarks results to the test metrics service."
                    sh """
                    poetry run python -m verification_testing.src.metrics_cli --test-name ${params.TEST_NAME} \
                                                                              --pipeline-branch ${params.PIPELINE_IMAGE_TAG} \
                                                                              --assembly-type ${params.ASSEMBLY} \

                    """
                }
            }
        }
    }
    post {
        always {
            script {
                if (params.SAVE_LOGS_DIR == true) {
                    echo "Archive artifacts"
                    sh "cp -r ${WORK_LOGS_DIR} ./logs"
                    sh "tar -czvf logs.tar.gz logs --remove-files"
                    archiveArtifacts(artifacts: 'logs.tar.gz')
                }
            }
        }
        success {
            slackSend(
                color: '#00FF00',
                channel: "${env.SLACK_CHANNEL}",
                message: """
${buildSlackMessage(true)}
"""
            )
        }
        failure {
            slackSend(
                color: '#FF0000',
                channel: "${env.SLACK_CHANNEL}",
                message: """
${buildSlackMessage(false)}
"""

            )
        }
    }
}
