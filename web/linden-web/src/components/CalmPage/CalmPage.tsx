import type {ReactNode} from 'react';
import styles from './CalmPage.module.css';
import {AppIcon} from "../AppIcon/AppIcon";

interface CalmPageProps {
    readonly children: ReactNode;
    /** The one way on – at thumb height. */
    readonly action?: ReactNode;
}

/** A quiet screen in the front door's look: the symbol placed high, a few words, one way on (UX-011). */
export function CalmPage({children, action}: CalmPageProps) {
    return (
        <main className={styles.page}>
            <div className={styles.top}>
                <AppIcon decorative/>
                {children}
            </div>
            {action !== undefined && <div className={styles.bottom}>{action}</div>}
        </main>
    );
}

export const calmDots = styles.dots;
