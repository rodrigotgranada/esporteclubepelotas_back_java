package com.esporteclubepelotas.api.modules.news.workflow;

public final class NewsPublishWorkflowConstants {

    public static final String WORKFLOW_TYPE = "NEWS_PUBLISH_WORKFLOW";
    public static final String STEP_1_PREPARE_AND_SNAPSHOT = "STEP_1_PREPARE_AND_SNAPSHOT";
    public static final String STEP_2_DISPATCH_EMAILS = "STEP_2_DISPATCH_EMAILS";
    public static final String STEP_3_FINALIZE_PUBLICATION = "STEP_3_FINALIZE_PUBLICATION";
    public static final int DEFAULT_MAX_ATTEMPTS = 5;

    private NewsPublishWorkflowConstants() {
    }

    public static String businessKey(Object articleId) {
        return "NEWS_PUBLISH:" + articleId;
    }
}
