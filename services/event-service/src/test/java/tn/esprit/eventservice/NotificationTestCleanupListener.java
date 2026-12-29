package tn.esprit.eventservice;

import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;
import tn.esprit.eventservice.repository.NotificationRepository;

public class NotificationTestCleanupListener extends AbstractTestExecutionListener {

    @Override
    public void afterTestClass(TestContext testContext) {
        ApplicationContext ctx = testContext.getApplicationContext();
        if (ctx.containsBean("notificationRepository")) {
            ctx.getBean(NotificationRepository.class).deleteAll();
        }
    }
}
