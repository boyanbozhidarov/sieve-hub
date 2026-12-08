package com.sievehub.isolation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import com.sievehub.isolation.exception.MissingClientContextException;
import com.sievehub.isolation.logging.MdcKeys;
import com.sievehub.isolation.model.ClientId;

class ClientContextTest {

    private static final ClientId A = new ClientId(UUID.randomUUID());
    private static final ClientId B = new ClientId(UUID.randomUUID());

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void current_withoutContext_throws() {
        assertThatThrownBy(ClientContext::current).isInstanceOf(MissingClientContextException.class);
        assertThat(ClientContext.currentIfPresent()).isEmpty();
    }

    @Test
    void runAs_setsClientOnlyForTheCall() {
        ClientId seen = ClientContext.runAs(A, ClientContext::current);

        assertThat(seen).isEqualTo(A);
        assertThat(ClientContext.currentIfPresent()).isEmpty();
    }

    @Test
    void runAs_restoresOuterClientAfterNestedCall() {
        ClientContext.runAs(A, () -> {
            assertThat(ClientContext.runAs(B, ClientContext::current)).isEqualTo(B);
            assertThat(ClientContext.current()).isEqualTo(A);
        });
        assertThat(ClientContext.currentIfPresent()).isEmpty();
    }

    @Test
    void runAs_clearsClientWhenActionThrows() {
        assertThatThrownBy(() -> ClientContext.runAs(A, () -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(ClientContext.currentIfPresent()).isEmpty();
    }

    @Test
    void runAs_doesNotLeakToOtherThreads() throws Exception {
        ClientContext.runAs(A, () -> {
            Thread other = Thread.ofVirtual().start(() -> assertThat(ClientContext.currentIfPresent()).isEmpty());
            try {
                other.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    @Test
    void runAs_putsClientIntoMdcAndRestoresIt() {
        ClientContext.runAs(A, () -> {
            assertThat(MDC.get(MdcKeys.CLIENT_ID)).isEqualTo(A.toString());
            ClientContext.runAs(B, () -> assertThat(MDC.get(MdcKeys.CLIENT_ID)).isEqualTo(B.toString()));
            assertThat(MDC.get(MdcKeys.CLIENT_ID)).isEqualTo(A.toString());
        });
        assertThat(MDC.get(MdcKeys.CLIENT_ID)).isNull();
    }

    @Test
    void wrap_handsClientAndMdcToAnotherThreadAndRestoresIt() throws Exception {
        AtomicReference<ClientId> client = new AtomicReference<>();
        AtomicReference<String> requestId = new AtomicReference<>();
        MDC.put(MdcKeys.REQUEST_ID, "req-1");
        Runnable task = ClientContext.runAs(A, () -> ClientContext.wrap(() -> {
            client.set(ClientContext.current());
            requestId.set(MDC.get(MdcKeys.REQUEST_ID));
        }));
        MDC.clear();

        AtomicReference<Boolean> restored = new AtomicReference<>();
        Thread other = Thread.ofVirtual().start(() -> {
            task.run();
            restored.set(ClientContext.currentIfPresent().isEmpty() && MDC.get(MdcKeys.REQUEST_ID) == null);
        });
        other.join();

        assertThat(client.get()).isEqualTo(A);
        assertThat(requestId.get()).isEqualTo("req-1");
        assertThat(restored.get()).isTrue();
    }
}
