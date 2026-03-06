#!groovy

// This is the dependency of Jenkins script.

TEST_NAME = "test_alignment_qc_call_snvs_indels"

INPUT_SAMPLE_FASTQ_R1 = ".gz"
INPUT_SAMPLE_FASTQ_R2 = ".gz"

OUTPUT_VCF = "name.vcf"
TRUTH_VCF = "name.vcf.gz"
COMPARISON_TYPE_VCF = "diff_without_headers"

//JSON params
OUTPUT_JSON = "name.json"
TRUTH_JSON = "name.json"
COMPARISON_TYPE_JSON = "diff_json_without_timestamps"
ASSEMBLY = ''
PIPELINE_TYPE = '-'
PIPELINE_IMAGE_NAME = ''
SAVE_LOGS_DIR = false

DATA_DIR = "/working_dir"

NODE_SELECTOR = "-"
PERSISTENT_VOLUME_CLAIM = ""
LIMITS_CPU = ""
LIMITS_MEMORY = ""
REQUESTS_CPU = ""
REQUESTS_MEMORY = ""

EXCLUDE_VARIANT_COLUMNS = 'INFO'

// Sample parameters
SAMPLE_PARAMS_MAP = [
'agilent': [
    'BAITSET': '_',
    'SAMPLE_SEX': '_',
    'KEY_1': '_',
    'KEY_2': '_',
],
'tso500': [
    'BAITSET': '_',
    'SAMPLE_SEX': '_',
    'KEY_1': '_',
    'KEY_2': '_',
],
'oncospan': [
    'BAITSET': '_',
    'SAMPLE_SEX': '_',
    'KEY_1': '_',
    'KEY_2': '_',
]]


def getJenkinsBranchName() {
    return "${env.BRANCH_NAME.replace("/", "%2F")}"
}

def getDockerTag(branch, branchBuildNumber) {
    return "${branch.replaceAll(/(\/|-|%2F)/, '_')}_${branchBuildNumber}"
}

PIPELINE_JOB_BASE_NAME = "${getJenkinsBranchName()}"

def buildJob(TESTCASE, KUBE_CLUSTER_NAME, KUBE_NAMESPACE, KUBE_SERVICE_ACCOUNT) {
    SAMPLE_PARAMS = SAMPLE_PARAMS_MAP[TESTCASE]
    build job: "${PIPELINE_JOB_BASE_NAME}",
        parameters: [
            string(name: "PIPELINE_IMAGE_NAME", value: "${PIPELINE_IMAGE_NAME}"),
            string(name: "PIPELINE_IMAGE_TAG", value: "${getDockerTag(params.PIPELINE_BRANCH_NAME, params.PIPELINE_BRANCH_BUILD_NUMBER)}"),
            string(name: "OUTPUT_VCF", value: "${OUTPUT_VCF}"),
            string(name: "TRUTH_VCF", value: "${TRUTH_VCF}"),
            string(name: "OUTPUT_JSON", value: "${OUTPUT_JSON}"),
            string(name: "TRUTH_JSON", value: "${TRUTH_JSON}"),
            string(name: "EXCLUDE_VARIANT_COLUMNS", value: "${EXCLUDE_VARIANT_COLUMNS}"),

            string(
                name: "PIPELINE_RUN_COMMAND",
                value: """python alignment_qc_call_snvs_indels.py \
                        --work-dir ${DATA_DIR} \
                        --job-id 1 \
                        --baitset "${SAMPLE_PARAMS['BAITSET']}" \
                        --sample-sex "${SAMPLE_PARAMS['SAMPLE_SEX']}" \
                        --tumour-type-oncotree-code "${SAMPLE_PARAMS['ONCOTREE_CODE']}" \
                        --tumour-type-oncotree-version "" \
                        --congenica-url "http:\\localhost" \
                        --congenica-service-token "foo" \
                        --default-data-file-storage-type "local" \
                        --patient-id 1 \
                        --verbose 20 \
                        --reference-genome-dataset-version "" \
                        --cava-dataset-version "" \
                        --common-dataset-version "" \
                        --sample-fastq-r1 ${DATA_DIR}/${INPUT_SAMPLE_FASTQ_R1} \
                        --sample-fastq-r2 ${DATA_DIR}/${INPUT_SAMPLE_FASTQ_R2} \
                        --skip-output-registration"""),
            string(name: "TEST_NAME", value: "${TEST_NAME}/${TESTCASE}"),
            string(name: "COMPARISON_TYPE_JSON", value: "${COMPARISON_TYPE_JSON}"),
            string(name: "COMPARISON_TYPE_VCF", value: "${COMPARISON_TYPE_VCF}"),
            string(name: "PIPELINE_TYPE", value: "${PIPELINE_TYPE}"),
            string(name: "ASSEMBLY", value: "${ASSEMBLY}"),
            string(name: "NODE_SELECTOR", value: "${NODE_SELECTOR}"),
            string(name: "LIMITS_CPU", value: "${LIMITS_CPU}"),
            string(name: "LIMITS_MEMORY", value: "${LIMITS_MEMORY}"),
            string(name: "REQUESTS_CPU", value: "${REQUESTS_CPU}"),
            string(name: "REQUESTS_MEMORY", value: "${REQUESTS_MEMORY}"),
            string(name: "REQUESTS_SIZE_PVC", value: "${SAMPLE_PARAMS['REQUESTS_SIZE_PVC']}"),
            booleanParam(name: "SAVE_LOGS_DIR", value: "${SAVE_LOGS_DIR}"),
            string(name: "DESCRIPTION", value: "Data type: ${TESTCASE}"),
            string(name: "KUBE_CLUSTER_NAME", value: "${KUBE_CLUSTER_NAME}"),
            string(name: "PERSISTENT_VOLUME_CLAIM", value: "${PERSISTENT_VOLUME_CLAIM}"),
            string(name: "KUBE_NAMESPACE", value: "${KUBE_NAMESPACE}"),
            string(name: "KUBE_SERVICE_ACCOUNT", value: "${KUBE_SERVICE_ACCOUNT}"),
        ]
}

return this
