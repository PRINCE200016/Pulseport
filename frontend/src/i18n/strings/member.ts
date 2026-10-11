// Strings for the member app and the public join page; loaded with those chunks
import { registerStrings } from '../register';
import memberEn from '../../features/member/i18n/en.json';
import memberHi from '../../features/member/i18n/hi.json';
import accountEn from '../../features/account/i18n/en.json';
import accountHi from '../../features/account/i18n/hi.json';

registerStrings({ ...memberEn, ...accountEn }, { ...memberHi, ...accountHi });
