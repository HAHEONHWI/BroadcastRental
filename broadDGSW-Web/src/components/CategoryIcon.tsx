import {
  Aperture,
  Camera,
  CameraPlus,
  Laptop,
  Lightbulb,
  Microphone,
  MonitorPlay,
  Package,
  SpeakerHifi,
  VideoCamera,
  type IconProps,
} from '@phosphor-icons/react'
import type { ComponentType } from 'react'

const ICONS: Record<string, ComponentType<IconProps>> = {
  카메라: Camera,
  렌즈: Aperture,
  삼각대: CameraPlus,
  프롬프터: MonitorPlay,
  액션캠: VideoCamera,
  마이크: Microphone,
  조명: Lightbulb,
  음향: SpeakerHifi,
  노트북: Laptop,
}

export function CategoryIcon({ category, ...props }: { category: string } & IconProps) {
  const Icon = ICONS[category] ?? Package
  return <Icon {...props} />
}
