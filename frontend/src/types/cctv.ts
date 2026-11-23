export type CCTVStatus = 'ONLINE' | 'OFFLINE'

export interface CCTVItem {
  id: number
  uuid: string
  name: string
  url: string
  lat: number | string
  lng: number | string
  dinas: string
  vendor?: string
  status: CCTVStatus
}

export interface CCTVDatasetResponse {
  title: string
  total_cameras: number
  total_online: number
  total_offline: number
  generated_at: string
  data: CCTVItem[]
}

export interface VehicleBreakdown {
  car: number
  motorcycle: number
  bus: number
  truck: number
}

export type CongestionStatus = 'Kosong' | 'Normal' | 'Macet'

export interface DetectionBox {
  track_id?: number
  class_id: number
  class_name: 'car' | 'motorcycle' | 'bus' | 'truck'
  label: string
  confidence: number
  bbox: [number, number, number, number]
  bbox_normalized: [number, number, number, number]
  is_crossed?: boolean
}

export interface CountingLineStats {
  enabled: boolean
  p1: [number, number]
  p2: [number, number]
  line_y: number
  total_crossed: number
  dir_a_count: number
  dir_b_count: number
  breakdown: VehicleBreakdown
}

export interface TrafficAnalysis {
  total_vehicles: number
  breakdown: VehicleBreakdown
  status: CongestionStatus
  analyzed_at: string
  camera_id?: number
  camera_name?: string
  frame_width?: number
  frame_height?: number
  detections?: DetectionBox[]
  model_name?: string
  counting_line?: CountingLineStats
  error?: string
}

export type ViewMode = 'split' | 'video' | 'map' | 'list'

export type CategoryTab = 'all' | 'favorites' | 'online' | 'offline'
