package com.sievehub.isolation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sievehub.isolation.exception.MissingClientContextException;
import com.sievehub.isolation.model.ClientId;

class ClientContextTest {

    private static final ClientId A = new ClientId(UUID.randomUUID());
    private static final ClientId B = new ClientId(UUID.randomUUID());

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
}
