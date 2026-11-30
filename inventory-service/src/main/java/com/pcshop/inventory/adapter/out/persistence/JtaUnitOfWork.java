package com.pcshop.inventory.adapter.out.persistence;

import com.pcshop.inventory.application.port.out.UnitOfWork;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.OptimisticLockException;
import org.hibernate.StaleStateException;
import org.jboss.logging.Logger;

/** Transaction JTA của Quarkus; xung đột optimistic lock (version) của Hibernate thì làm lại. */
@ApplicationScoped
public class JtaUnitOfWork implements UnitOfWork {

    private static final Logger LOG = Logger.getLogger(JtaUnitOfWork.class);
    private static final int MAX_ATTEMPTS = 5;

    @Override
    public void runWithRetry(Runnable work) {
        for (int attempt = 1; ; attempt++) {
            try {
                QuarkusTransaction.requiringNew().run(work);
                return;
            } catch (RuntimeException e) {
                if (!isConcurrentModification(e) || attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                LOG.debugf("Xung đột tồn kho, thử lại lần %d", attempt + 1);
            }
        }
    }

    @Override
    public void runInNewTransaction(Runnable work) {
        QuarkusTransaction.requiringNew().run(work);
    }

    @Override
    public boolean isConcurrentModification(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof OptimisticLockException || t instanceof StaleStateException) {
                return true;
            }
        }
        return false;
    }
}
