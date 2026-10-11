import type { ReactNode } from 'react';
import { Drawer, Grid } from 'antd';

interface SheetProps {
  open: boolean;
  onClose: () => void;
  title: ReactNode;
  children: ReactNode;
  footer?: ReactNode;
}

/**
 * Bottom sheet below md, right drawer from md (Design.md 6.5). AntD's Drawer gives the focus trap,
 * Esc, scrim close and focus return to the trigger.
 */
export const Sheet = ({ open, onClose, title, children, footer }: SheetProps) => {
  const screens = Grid.useBreakpoint();
  const phone = !screens.md;
  return (
    <Drawer
      open={open}
      onClose={onClose}
      title={title}
      footer={footer}
      placement={phone ? 'bottom' : 'right'}
      height={phone ? 'auto' : undefined}
      width={phone ? undefined : 400}
      rootClassName={phone ? 'pp-sheet pp-sheet--bottom' : 'pp-sheet'}
      styles={{ body: { padding: '8px 16px calc(16px + env(safe-area-inset-bottom))' } }}
      destroyOnHidden
    >
      {children}
    </Drawer>
  );
};
