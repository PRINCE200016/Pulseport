// Strings for the admin shells (Platform, Owner, Branch); loaded with the AdminLayout chunk
import { registerStrings } from '../register';
import platformEn from '../../features/platform/i18n/en.json';
import platformHi from '../../features/platform/i18n/hi.json';
import ownerEn from '../../features/owner/i18n/en.json';
import ownerHi from '../../features/owner/i18n/hi.json';
import staffEn from '../../features/staff/i18n/en.json';
import staffHi from '../../features/staff/i18n/hi.json';
import accountEn from '../../features/account/i18n/en.json';
import accountHi from '../../features/account/i18n/hi.json';

registerStrings({ ...platformEn, ...ownerEn, ...staffEn, ...accountEn }, { ...platformHi, ...ownerHi, ...staffHi, ...accountHi });
