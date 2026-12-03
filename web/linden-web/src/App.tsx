import {PayloadFormat} from 'linden-crypto';

export function App() {
    console.log('break check');
    return (
        <main>
            <p>Skeleton – the fake lock writes format byte {PayloadFormat.FakeLock}.</p>
        </main>
    );
}
