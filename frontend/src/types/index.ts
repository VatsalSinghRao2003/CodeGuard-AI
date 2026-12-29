export type Severity = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW' | 'INFO';

export type QualityGateStatus =
  | 'PASS'
  | 'WARN'
  | 'REQUIRE_HUMAN_APPROVAL'
  | 'BLOCK';

export type ReviewStatus =
  | 'PENDING'
  | 'QUEUED'
  | 'RUNNING'
  | 'IN_PROGRESS'
  | 'COMPLETED'
  | 'FAILED'
  | string;

export type FeedbackAction =
  | 'ACCEPTED'
  | 'DISMISSED'
  | 'FALSE_POSITIVE'
  | 'RESOLVED';

export type Role = 'OWNER' | 'ADMIN' | 'MEMBER' | 'REVIEWER' | 'VIEWER' | string;

export interface User {
  id: string;
  email: string;
  name?: string;
  fullName?: string;
  avatarUrl?: string;
  role?: Role;
  createdAt?: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken?: string;
  token?: string;
  tokenType?: string;
  user?: User;
  organizations?: Array<{ id: string; name: string; slug?: string; planTier?: string }>;
  expiresIn?: number;
  expiresInMs?: number;
}

export interface MeResponse {
  user: User;
  organizations?: Array<{ id: string; name: string; slug?: string; planTier?: string }>;
}

export interface Organization {
  id: string;
  name: string;
  slug?: string;
  description?: string;
  plan?: string;
  role?: Role;
  memberCount?: number;
  repositoryCount?: number;
  createdAt?: string;
  updatedAt?: string;
}

export interface OrgMember {
  id: string;
  userId?: string;
  email: string;
  name?: string;
  fullName?: string;
  role: Role;
  joinedAt?: string;
  createdAt?: string;
}

export interface AuditLog {
  id: string;
  action: string;
  actorEmail?: string;
  actorName?: string;
  resource?: string;
  resourceType?: string;
  resourceId?: string;
  details?: string | Record<string, unknown>;
  ipAddress?: string;
  createdAt: string;
}

export interface Repository {
  id: string;
  organizationId?: string;
  name: string;
  fullName?: string;
  description?: string;
  url?: string;
  cloneUrl?: string;
  defaultBranch?: string;
  language?: string;
  primaryLanguage?: string;
  provider?: string;
  visibility?: string;
  status?: string;
  lastScanAt?: string;
  lastScannedAt?: string;
  lastScore?: number;
  qualityGateStatus?: QualityGateStatus;
  openFindings?: number;
  createdAt?: string;
  updatedAt?: string;
}

export interface PullRequest {
  id: string;
  repositoryId: string;
  number: number;
  title: string;
  author?: string;
  sourceBranch?: string;
  targetBranch?: string;
  status?: string;
  qualityGateStatus?: QualityGateStatus;
  latestReviewId?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface ToolReport {
  id?: string;
  tool?: string;
  toolName?: string;
  name?: string;
  language?: string;
  status: string;
  findingsCount?: number;
  durationMs?: number;
  summary?: string;
  details?: string;
  error?: string;
  version?: string;
  versionInfo?: string;
}

export interface ReviewFinding {
  id: string;
  reviewId?: string;
  title: string;
  description?: string;
  message?: string;
  impact?: string;
  severity: Severity;
  category?: string;
  ruleId?: string;
  rule?: string;
  tool?: string;
  toolSource?: string;
  filePath?: string;
  path?: string;
  lineStart?: number;
  startLine?: number;
  lineEnd?: number;
  endLine?: number;
  line?: number;
  column?: number;
  evidence?: string;
  snippet?: string;
  codeSnippet?: string;
  suggestedFix?: string;
  remediation?: string;
  cwe?: string;
  cweId?: string;
  owasp?: string;
  owaspCategory?: string;
  verificationStatus?: string;
  aiGenerated?: boolean;
  confidence?: number;
  status?: string;
  feedbackAction?: FeedbackAction;
  feedbackComment?: string;
  createdAt?: string;
}

export interface ReviewFile {
  id?: string;
  path?: string;
  filePath?: string;
  language?: string;
  content: string;
  lineCount?: number;
  findingsCount?: number;
}

export interface DependencyEdge {
  id?: string;
  from?: string;
  to?: string;
  source?: string;
  target?: string;
  sourceModule?: string;
  targetModule?: string;
  type?: string;
  dependencyType?: string;
  weight?: number;
  circular?: boolean;
  violation?: boolean;
  violationNote?: string;
}

export interface CircularDependency {
  cycle?: string[];
  path?: string[];
  modules?: string[];
  severity?: Severity;
  description?: string;
}

export interface LayerViolation {
  from?: string;
  to?: string;
  source?: string;
  target?: string;
  rule?: string;
  reason?: string;
  description?: string;
  severity?: Severity;
}

export interface ProductionRisk {
  id?: string;
  title?: string;
  scenario?: string;
  affectedComponent?: string;
  description?: string;
  evidence?: string;
  potentialImpact?: string;
  severity: Severity;
  category?: string;
  filePath?: string;
  line?: number;
  impact?: string;
  mitigation?: string;
  recommendation?: string;
  verificationStatus?: string;
}

export interface TestGap {
  id?: string;
  target?: string;
  className?: string;
  methodName?: string;
  symbolName?: string;
  gapType?: string;
  filePath?: string;
  severity?: Severity;
  priority?: Severity;
  riskLevel?: Severity;
  reason?: string;
  description?: string;
  suggestedTest?: string;
  junitSkeleton?: string;
  coverage?: number;
}

export interface ReviewIntelligence {
  dependencies?: DependencyEdge[];
  circularCount?: number;
  violationCount?: number;
  circularDependencies?: CircularDependency[];
  layerViolations?: LayerViolation[];
  productionRisks?: ProductionRisk[];
  riskScenarios?: ProductionRisk[];
  testGaps?: TestGap[];
  summary?: Record<string, unknown>;
}

export interface ReviewInsights {
  backdoorCount: number;
  loopholeCount: number;
  optimizationCount: number;
  suggestionsCount: number;
  optimizationScore: number;
  estimatedOptimizationGainPct: number;
  securityGrade: string;
}

export interface ReviewDetailResponse {
  review: Review;
  repositoryName?: string;
  toolResults?: ToolReport[];
  insights?: ReviewInsights;
}

export interface Review {
  id: string;
  organizationId?: string;
  repositoryId?: string;
  repositoryName?: string;
  pullRequestId?: string;
  title?: string;
  source?: string;
  status: ReviewStatus;
  qualityGateStatus?: QualityGateStatus;
  qualityGateDecision?: QualityGateStatus;
  qualityGate?: QualityGateStatus;
  qualityGateReason?: string;
  qualityScore?: number;
  overallScore?: number;
  securityScore?: number;
  maintainabilityScore?: number;
  reliabilityScore?: number;
  filesCount?: number;
  filesAnalyzed?: number;
  linesAnalyzed?: number;
  totalFiles?: number;
  findingsCount?: number;
  totalFindings?: number;
  criticalCount?: number;
  highCount?: number;
  mediumCount?: number;
  lowCount?: number;
  infoCount?: number;
  aiStatus?: string;
  aiProvider?: string;
  aiProviderUsed?: string;
  aiModel?: string;
  aiSummary?: string;
  summary?: string;
  toolReports?: ToolReport[];
  toolResults?: ToolReport[];
  tools?: ToolReport[];
  durationMs?: number;
  createdAt?: string;
  completedAt?: string;
  updatedAt?: string;
}

export interface PaginatedResponse<T> {
  items?: T[];
  content?: T[];
  data?: T[];
  reviews?: T[];
  findings?: T[];
  total?: number;
  totalElements?: number;
  page?: number;
  size?: number;
  totalPages?: number;
}

export interface SecuritySummary {
  total?: number;
  totalFindings?: number;
  critical?: number;
  criticalCount?: number;
  high?: number;
  highCount?: number;
  secrets?: number;
  mediumCount?: number;
  lowCount?: number;
  infoCount?: number;
  securityScore?: number;
  openVulnerabilities?: number;
  resolvedVulnerabilities?: number;
  bySeverity?: Array<{ severity: string; count: number }>;
  byCategory?: Array<{ category: string; count: number }>;
  byCwe?: Array<{ cwe: string; count: number }>;
  byOwasp?: Array<{ owasp: string; count: number }> | Record<string, number>;
  [key: string]: unknown;
}

export interface DashboardAnalytics {
  connectedRepositories?: number;
  totalRepositories?: number;
  totalReviews?: number;
  totalFindings?: number;
  openCritical?: number;
  criticalFindings?: number;
  highFindings?: number;
  securityFindings?: number;
  averageQualityScore?: number;
  qualityScore?: number;
  passRate?: number;
  reviewSuccessRate?: number;
  openRisks?: number;
  securityScore?: number;
  severityBreakdown?: Record<string, number>;
  qualityTrend?: Array<{ label?: string; date: string; score: number; critical?: number; reviews?: number; findings?: number }>;
  findingsBySeverity?: Array<{ severity: string; count: number }>;
  reviewActivity?: Array<{ date: string; count: number; passed?: number; blocked?: number }>;
  recentReviews?: Review[];
  recentActivity?: AuditLog[];
  [key: string]: unknown;
}

export interface QualityPolicy {
  id?: string;
  organizationId?: string;
  version?: number;
  name: string;
  description?: string;
  isDefault?: boolean;
  maxCritical?: number;
  maxCriticalFindings?: number;
  maxHigh?: number;
  maxHighFindings?: number;
  maxMedium?: number;
  maxMediumFindings?: number;
  blockOnSecrets?: boolean;
  blockOnBreakingApi?: boolean;
  allowAiOnlyBlocking?: boolean;
  criticalAction?: QualityGateStatus;
  highAction?: QualityGateStatus;
  mediumAction?: QualityGateStatus;
  lowAction?: QualityGateStatus;
  minQualityScore?: number;
  minSecurityScore?: number;
  minTestCoverage?: number;
  blockOnCircularDependencies?: boolean;
  requireHumanApprovalOnHigh?: boolean;
  enabled?: boolean;
  active?: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface AiStatusInfo {
  configuredProvider?: string;
  defaultModel?: string;
  localOnly?: boolean;
  openAiKeyPresent?: boolean;
}

export interface AppSettings {
  id?: string;
  organizationId?: string;
  aiProvider?: string;
  aiModel?: string;
  aiLocalOnly?: boolean;
  aiEnabled?: boolean;
  aiStatus?: string | AiStatusInfo;
  githubStatus?: { configured?: boolean; status?: string };
  notifyOnCritical?: boolean;
  notifyOnReviewDone?: boolean;
  autoScanPr?: boolean;
  maxFilesPerScan?: number;
  excludedPaths?: string;
  apiKeyConfigured?: boolean;
  defaultQualityGatePolicyId?: string;
  emailNotifications?: boolean;
  slackWebhookUrl?: string;
  autoScanOnPush?: boolean;
  theme?: 'dark' | 'light';
  updatedAt?: string;
  [key: string]: unknown;
}

export interface GitHubStatus {
  configured?: boolean;
  connected?: boolean;
  status?: string;
  username?: string;
  account?: string;
  accountLogin?: string;
  callbackUrl?: string;
  avatarUrl?: string;
  installationId?: string;
  connectedAt?: string;
  lastSyncedAt?: string;
  webhookSecretConfigured?: boolean;
  reposCount?: number;
  message?: string;
}

export interface NotificationItem {
  id: string;
  title?: string;
  message: string;
  type?: string;
  severity?: Severity;
  read: boolean;
  link?: string;
  createdAt: string;
}

export interface TechnicalDebtItem {
  id?: string;
  module?: string;
  moduleName?: string;
  filePath?: string;
  name?: string;
  complexity?: number;
  complexityScore?: number;
  cyclomaticComplexity?: number;
  duplicationCount?: number;
  maintainabilityIndex?: number;
  maintainabilityIdx?: number;
  issueCount?: number;
  debtMinutes?: number;
  estimatedHours?: number;
  codeSmells?: number;
  duplication?: number;
  linesOfCode?: number;
  priority?: Severity;
  recordedAt?: string;
}

export interface ArchitectureAnalytics {
  totalModules?: number;
  totalDependencies?: number;
  circularCount?: number;
  violationCount?: number;
  dependencies?: DependencyEdge[];
  circularDependencies?: CircularDependency[];
  layerViolations?: LayerViolation[];
  testGaps?: TestGap[];
  modules?: Array<{ name: string; layer?: string; inbound?: number; outbound?: number; complexity?: number }>;
  [key: string]: unknown;
}

export interface SnapshotDeletionResult {
  reviewId?: string;
  deletedCount?: number;
  message?: string;
  deletedAt?: string;
}

export interface ReviewComparison {
  baseReviewId?: string;
  targetReviewId?: string;
  addedFindings?: ReviewFinding[];
  resolvedFindings?: ReviewFinding[];
  unchangedCount?: number;
  scoreDelta?: number;
  baseScore?: number;
  targetScore?: number;
  summary?: string;
  [key: string]: unknown;
}

export interface AiRuntimeStatus {
  provider?: string;
  configuredProvider?: string;
  model?: string;
  defaultModel?: string;
  localOnly?: boolean;
  available?: boolean;
  status?: string;
  endpoint?: string;
  installedModels?: string[];
  models?: string[];
  setupCommand?: string;
  message?: string;
  mode?: string;
}

export interface AiExplainRequest {
  findingId?: string;
  title?: string;
  description?: string;
  codeSnippet?: string;
  code?: string;
  language?: string;
  findingTitle?: string;
  filePath?: string;
  context?: string;
  reviewId?: string;
}

export interface AiExplainResponse {
  explanation?: string;
  rootCause?: string;
  impact?: string;
  recommendation?: string;
  providerUsed?: string;
  provider?: string;
  model?: string;
  status?: string;
  mode?: string;
  autoApplied?: boolean;
  aiGenerated?: boolean;
  details?: string;
  message?: string;
}

export interface AiFixRequest {
  codeSnippet?: string;
  code?: string;
  language?: string;
  title?: string;
  description?: string;
  issue?: string;
  findingId?: string;
  filePath?: string;
  remediation?: string;
  reviewId?: string;
}

export interface AiFixResponse {
  suggestion?: string;
  suggestedFix?: string;
  fixedCode?: string;
  diff?: string;
  explanation?: string;
  rationale?: string;
  providerUsed?: string;
  provider?: string;
  model?: string;
  status?: string;
  mode?: string;
  autoApplied?: boolean;
  requiresHumanReview?: boolean;
  aiGenerated?: boolean;
  details?: string;
  message?: string;
}

export interface AiGenerateTestsRequest {
  codeSnippet?: string;
  code?: string;
  language?: string;
  framework?: string;
  filePath?: string;
  focusArea?: string;
  className?: string;
  reviewId?: string;
}

export interface AiGenerateTestsResponse {
  generatedTests?: string;
  tests?: string;
  testCode?: string;
  framework?: string;
  explanation?: string;
  providerUsed?: string;
  provider?: string;
  model?: string;
  status?: string;
  mode?: string;
  autoApplied?: boolean;
  requiresHumanReview?: boolean;
  aiGenerated?: boolean;
  details?: string;
  message?: string;
}

export interface AiQaRequest {
  organizationId?: string;
  question: string;
  reviewId?: string;
  repositoryId?: string;
  codeContext?: string;
  language?: string;
  limit?: number;
}

export interface AiQaResponse {
  answer?: string;
  retrievalMode?: string;
  citations?: Array<{
    filePath?: string;
    startLine?: number;
    endLine?: number;
    line?: number;
    symbolName?: string;
    score?: number;
    snippet?: string;
  }>;
  mode?: string;
  providerUsed?: string;
  provider?: string;
  model?: string;
  status?: string;
  autoApplied?: boolean;
  aiGenerated?: boolean;
  details?: string;
  message?: string;
}

export interface AiSearchRequest {
  organizationId?: string;
  query: string;
  reviewId?: string;
  repositoryId?: string;
  limit?: number;
}

export interface AiSearchHit {
  chunkId?: string;
  id?: string;
  repositoryId?: string;
  filePath?: string;
  startLine?: number;
  endLine?: number;
  lineStart?: number;
  lineEnd?: number;
  snippet?: string;
  content?: string;
  score?: number;
  language?: string;
  symbolName?: string;
  symbol?: string;
  chunkType?: string;
  source?: string;
}

export interface AiSearchResponse {
  results?: AiSearchHit[];
  hits?: AiSearchHit[];
  mode?: string;
  searchMode?: string;
  provider?: string;
  model?: string;
  message?: string;
}
