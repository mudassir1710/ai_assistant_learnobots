package com.learnobots.backend.service;

import com.learnobots.backend.dto.LearnerOption;
import com.learnobots.backend.entity.Learner;
import com.learnobots.backend.repository.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.regex.Pattern;

@Service
public class LearnerService {
    private static final Pattern LOCAL = Pattern.compile("[a-z0-9!#$%&'*+/=?^_`{|}~.-]{1,64}");
    private static final Pattern LABEL = Pattern.compile("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?");
    private final LearnerRepository learners;
    private final ProgressRepository progress;
    private final ChatSessionRepository sessions;
    private final ChatMessageRepository messages;
    private final MessageSourceRepository sources;

    public LearnerService(LearnerRepository learners, ProgressRepository progress,
                          ChatSessionRepository sessions, ChatMessageRepository messages,
                          MessageSourceRepository sources) {
        this.learners = learners;
        this.progress = progress;
        this.sessions = sessions;
        this.messages = messages;
        this.sources = sources;
    }

    public List<LearnerOption> options() {
        return learners.findAllByOrderByNameAscIdAsc();
    }

    public List<Learner> list() {
        return learners.findAll(Sort.by("name", "id"));
    }

    public Learner get(Long id) {
        return learners.findById(id).orElseThrow(NoSuchElementException::new);
    }

    @Transactional
    public Learner create(String name, String email) {
        return save(new Learner(), name, email);
    }

    @Transactional
    public Learner update(Long id, String name, String email) {
        return save(locked(id), name, email);
    }

    private Learner locked(Long id) {
        return learners.findForUpdateById(id).orElseThrow(NoSuchElementException::new);
    }

    private Learner save(Learner learner, String name, String email) {
        String displayName = name == null ? "" : name.strip();
        if (displayName.isEmpty() || displayName.length() > 255
                || displayName.codePoints().anyMatch(Character::isISOControl)
                || displayName.codePoints().noneMatch(c -> !Character.isSpaceChar(c) && Character.getType(c) != Character.FORMAT)) {
            throw new RequestValidationException("Enter a learner name of 1 to 255 characters.");
        }
        String address = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        if (!validEmail(address)) {
            throw new RequestValidationException("Enter a valid email address of at most 254 characters.");
        }
        if (learners.findByEmailIgnoreCase(address).filter(other -> !other.getId().equals(learner.getId())).isPresent()) {
            throw new DuplicateLearnerEmailException();
        }
        learner.setName(displayName);
        learner.setEmail(address);
        try {
            // Flush here so a simultaneous insert against the existing unique index also returns 409.
            return learners.saveAndFlush(learner);
        } catch (DataIntegrityViolationException e) {
            if (e.getMostSpecificCause() instanceof SQLException sql && sql.getErrorCode() == 1062) {
                throw new DuplicateLearnerEmailException();
            }
            throw e;
        }
    }

    private static boolean validEmail(String address) {
        int at = address.indexOf('@');
        if (address.length() > 254 || at <= 0 || address.contains("..")) return false;
        String local = address.substring(0, at);
        if (!LOCAL.matcher(local).matches() || local.startsWith(".") || local.endsWith(".")) return false;
        String[] labels = address.substring(at + 1).split("\\.", -1);
        if (labels.length < 2) return false;
        for (String label : labels) {
            if (!LABEL.matcher(label).matches()) return false;
        }
        return true;
    }

    @Transactional
    public void delete(Long id) {
        Learner learner = locked(id);
        // Both anonymous and other learners' sessions are outside this query, even on a shared browser.
        var owned = sessions.findByLearnerId(id);
        for (var session : owned) {
            var history = messages.findBySessionIdOrderByIdAsc(session.getId());
            for (var message : history) {
                sources.deleteAll(sources.findByMessageId(message.getId()));
            }
            messages.deleteAll(history);
        }
        sessions.deleteAll(owned);
        progress.deleteAll(progress.findByLearnerId(id));
        learners.delete(learner);
    }
}
