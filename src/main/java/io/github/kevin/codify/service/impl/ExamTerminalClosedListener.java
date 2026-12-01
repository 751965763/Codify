package io.github.kevin.codify.service.impl;

import io.github.kevin.codify.service.event.ExamSubmittedEvent;
import io.github.kevin.codify.ssh.SshSessionManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class ExamTerminalClosedListener {

    private final SshSessionManager sshSessionManager;

    @TransactionalEventListener
    public void onSubmitted(ExamSubmittedEvent event) {
        sshSessionManager.disconnectByExamSession(event.sessionId());
    }
}
