export type SecurityRole = 'admin' | 'operator' | 'auditor' | 'guest'

export interface UserSession {
  token: string
  user_id: string
  username: string
  full_name: string
  role: SecurityRole
  clearance: string
  department: string
  permissions: string[]
  created_at: string
  expires_at: number
  ip_address: string
}

export interface AuditEvent {
  event_id: string
  timestamp: string
  username: string
  role: string
  action: string
  resource: string
  status: 'SUCCESS' | 'FAILURE' | 'WARNING'
  ip_address: string
  details: Record<string, any>
  prev_hash: string
  hmac_signature: string
}

export interface SecurityIncident {
  id: string
  title: string
  type: string
  severity: 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL'
  status: 'OPEN' | 'INVESTIGATING' | 'CONTAINED' | 'RESOLVED'
  created_at: string
  reported_by: string
  description: string
  containment: string
}

export interface RiskItem {
  id: string
  title: string
  category: string
  likelihood: number
  impact: number
  risk_level: string
  mitigation: string
  status: 'MITIGATED' | 'MONITORED' | 'ACCEPTED'
}

export interface VendorItem {
  id: string
  vendor: string
  service: string
  sla_target: string
  security_rating: string
  last_audit: string
  status: 'APPROVED' | 'PENDING' | 'REVOKED'
}

export interface SystemIntegrityAsset {
  asset: string
  status: 'INTEGRAL' | 'CORRUPTED'
  sha256: string
  last_modified?: string
  total_records?: number
}

export interface SystemIntegrityResult {
  status: 'PASS' | 'FAIL'
  checked_at: string
  assets: SystemIntegrityAsset[]
}

export interface AuditVerificationResult {
  status: 'VALID' | 'COMPROMISED' | string
  valid?: boolean
  total_records?: number
  total_events?: number
  chain_head?: string
  verified_at?: string
  checked_at?: string
  message?: string
  corrupted_index?: number | null
  event_id?: string
}

export interface BackupResult {
  success?: boolean
  backup_id?: string
  backup_file?: string
  filename?: string
  size_bytes?: number
  sha256_checksum?: string
  sha256_manifest?: string
  created_at?: string
  rpo_guarantee?: string
  rto_guarantee?: string
  message?: string
}

export interface SecurityStatusSummary {
  status: string
  compliance_score: number
  accreditation: string
  assurance_level: string
  maintenance_mode: {
    enabled: boolean
    reason: string
    updated_at: string
  }
  integrity_status: string
  active_controls: Record<string, string>
}

