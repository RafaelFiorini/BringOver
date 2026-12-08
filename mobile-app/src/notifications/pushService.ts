import { Platform } from 'react-native';
import * as Device from 'expo-device';
import * as Notifications from 'expo-notifications';
import { apiRequest } from '../api/client';
import { deleteSecureItem, getSecureItem, setSecureItem } from '../storage/secureStorage';
import { DevicePlatform, DeviceTokenResponse } from '../types/api';

const PUSH_TOKEN_KEY = 'bringover_push_token';

if (Platform.OS !== 'web') {
  Notifications.setNotificationHandler({
    handleNotification: async () => ({
      shouldShowAlert: true,
      shouldPlaySound: true,
      shouldSetBadge: true,
    }),
  });
}

export interface PushRegistrationResult {
  status: 'registered' | 'web_unsupported' | 'simulator' | 'denied' | 'error';
  token?: string;
}

export async function registerPushDeviceIfSupported(): Promise<PushRegistrationResult> {
  if (Platform.OS === 'web') {
    return { status: 'web_unsupported' };
  }
  if (!Device.isDevice) {
    return { status: 'simulator' };
  }

  try {
    if (Platform.OS === 'android') {
      await Notifications.setNotificationChannelAsync('sla-alerts', {
        name: 'Alertas de Leads e SLA',
        importance: Notifications.AndroidImportance.MAX,
        vibrationPattern: [0, 250, 250, 250],
      });
    }

    const { status: existingStatus } = await Notifications.getPermissionsAsync();
    let finalStatus = existingStatus;
    if (existingStatus !== 'granted') {
      const { status } = await Notifications.requestPermissionsAsync();
      finalStatus = status;
    }
    if (finalStatus !== 'granted') {
      return { status: 'denied' };
    }

    const tokenObj = await Notifications.getDevicePushTokenAsync();
    const rawToken =
      typeof tokenObj.data === 'string' ? tokenObj.data : JSON.stringify(tokenObj.data);

    if (!rawToken) {
      return { status: 'error' };
    }

    const platform: DevicePlatform = Platform.OS === 'ios' ? 'IOS' : 'ANDROID';
    const deviceName = Device.modelName || `${Platform.OS.toUpperCase()} Device`;

    await apiRequest<DeviceTokenResponse>('/api/notifications/devices', {
      method: 'POST',
      body: { token: rawToken, platform, deviceName },
    });

    await setSecureItem(PUSH_TOKEN_KEY, rawToken);
    return { status: 'registered', token: rawToken };
  } catch {
    return { status: 'error' };
  }
}

export async function unregisterPushDevice(): Promise<void> {
  try {
    const savedToken = await getSecureItem(PUSH_TOKEN_KEY);
    if (!savedToken) return;
    await apiRequest<void>(`/api/notifications/devices/${encodeURIComponent(savedToken)}`, {
      method: 'DELETE',
    });
    await deleteSecureItem(PUSH_TOKEN_KEY);
  } catch {
    // non-fatal during logout
  }
}

export function subscribeToNotificationTap(onLeadTap: (leadId: number) => void): () => void {
  if (Platform.OS === 'web') {
    return () => {};
  }

  const sub = Notifications.addNotificationResponseReceivedListener((response) => {
    const data = response.notification.request.content.data as Record<string, unknown> | undefined;
    const rawLeadId = data?.leadId;
    const leadId = typeof rawLeadId === 'number' ? rawLeadId : Number(rawLeadId);
    if (Number.isFinite(leadId) && leadId > 0) {
      onLeadTap(leadId);
    }
  });

  return () => sub.remove();
}
