package app.gaslk.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class MutationFailurePolicyTest {
    @Test fun ioFailureIsAmbiguous() = assertTrue(MutationFailurePolicy.outcomeMayBeUnknown(IOException("timeout")))
    @Test fun compatibilityAfterMutationIsAmbiguous() = assertTrue(MutationFailurePolicy.outcomeMayBeUnknown(BackendCompatibilityException("unknown ack")))
    @Test fun server5xxIsAmbiguous() = assertTrue(MutationFailurePolicy.outcomeMayBeUnknown(BackendHttpException(503)))
    @Test fun client4xxIsNotAmbiguous() = assertFalse(MutationFailurePolicy.outcomeMayBeUnknown(BackendHttpException(400)))
    @Test fun explicitRejectionIsNotAmbiguous() = assertFalse(MutationFailurePolicy.outcomeMayBeUnknown(BackendOperationException("rejected")))
}
