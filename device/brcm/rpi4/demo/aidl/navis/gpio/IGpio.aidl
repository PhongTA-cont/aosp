package navis.gpio;
interface IGpio
{
    void gpioOpen(int gpioID);
    int gpioRead();
    void gpioWriteLow();
    void gpioWriteHigh();
    void gpioClose();
}