package entity;//Dữ liệu ứng viên & kết quả trích xuất CV
import enums.CandidateStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "candidates")
public class Candidate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(length = 100)
    private String email;

    @Column(length = 20)
    private String phone;

    @Column(name = "age_of_experience")
    private Integer ageOfExperience;

    @Column(name = "position_applied", length = 50)
    private String positionApplied;

    @Column(name = "cv_text", columnDefinition = "TEXT")
    private String cvText;

    @Column(name = "ai_score")
    private Double aiScore = 0.0;

    @Column(name = "ai_feedback", columnDefinition = "TEXT")
    private String aiFeedback;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private CandidateStatus status = CandidateStatus.PENDING;

    @Column(name = "scheduled_interview_time")
    private java.time.LocalDateTime scheduledInterviewTime;


    @Column(name = "interview_duration_minutes")
    private Integer interviewDurationMinutes = 45;

    @Lob
    @Column(name = "interview_questions", columnDefinition = "LONGTEXT")
    private String interviewQuestions;

    public Candidate() {
    }

    public Candidate(Long id, String fullName, String email, String phone, Integer ageOfExperience,
                     String positionApplied, String cvText, Double aiScore, String aiFeedback, CandidateStatus status, String interviewQuestions) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.ageOfExperience = ageOfExperience;
        this.positionApplied = positionApplied;
        this.cvText = cvText;
        this.aiScore = aiScore;
        this.aiFeedback = aiFeedback;
        this.status = status;
        this.interviewQuestions = interviewQuestions;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public Integer getYearsOfExperience() {
        return ageOfExperience;
    }

    public void setYearsOfExperience(Integer ageOfExperience) {
        this.ageOfExperience = ageOfExperience;
    }

    public String getPositionApplied() {
        return positionApplied;
    }

    public void setPositionApplied(String positionApplied) {
        this.positionApplied = positionApplied;
    }

    public String getCvText() {
        return cvText;
    }

    public void setCvText(String cvText) {
        this.cvText = cvText;
    }

    public Double getAiScore() {
        return aiScore;
    }

    public void setAiScore(Double aiScore) {
        this.aiScore = aiScore;
    }

    public String getAiFeedback() {
        return aiFeedback;
    }

    public void setAiFeedback(String aiFeedback) {
        this.aiFeedback = aiFeedback;
    }

    public CandidateStatus getStatus() {
        return status;
    }

    public void setStatus(CandidateStatus status) {
        this.status = status;
    }

    public String getInterviewQuestions() {
        return interviewQuestions;
    }

    public void setInterviewQuestions(String interviewQuestions) {
        this.interviewQuestions = interviewQuestions;
    }

    public java.time.LocalDateTime getScheduledInterviewTime() {
        return scheduledInterviewTime;
    }

    public void setScheduledInterviewTime(java.time.LocalDateTime scheduledInterviewTime) {
        this.scheduledInterviewTime = scheduledInterviewTime;
    }

    public Integer getInterviewDurationMinutes() {
        return interviewDurationMinutes;
    }

    public void setInterviewDurationMinutes(Integer interviewDurationMinutes) {
        this.interviewDurationMinutes = interviewDurationMinutes;
    }
}